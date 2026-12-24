package com.airtribe.recruiter.service;

import com.airtribe.recruiter.domain.model.IngestionReport;
import com.airtribe.recruiter.domain.model.ResumeChunk;
import com.airtribe.recruiter.domain.port.DocumentParserPort;
import com.airtribe.recruiter.domain.port.KeywordIndexPort;
import com.airtribe.recruiter.domain.port.ParsedResume;
import com.airtribe.recruiter.domain.port.ResumeParsingException;
import com.airtribe.recruiter.domain.port.ResumeVectorPort;
import com.airtribe.recruiter.entities.CandidateEntity;
import com.airtribe.recruiter.exception.ResumeStorageException;
import com.airtribe.recruiter.infrastructure.parser.MetaDataExtractor;
import com.airtribe.recruiter.infrastructure.parser.ResumeSectionChunker;
import com.airtribe.recruiter.infrastructure.security.PathSandboxGuard;
import com.airtribe.recruiter.repository.CandidateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class ResumeIngestionService {

    private static final Logger log = LoggerFactory.getLogger(ResumeIngestionService.class);

    private final PathSandboxGuard pathSandboxGuard;
    private final DocumentParserPort documentParserPort;
    private final MetaDataExtractor metaDataExtractor;
    private final ResumeSectionChunker resumeSectionChunker;
    private final CandidateRepository candidateRepository;
    private final KeywordIndexPort keywordIndexPort;
    private final ResumeVectorPort resumeVectorPort;

    public ResumeIngestionService(
            PathSandboxGuard pathSandboxGuard,
            DocumentParserPort documentParserPort,
            MetaDataExtractor metaDataExtractor,
            ResumeSectionChunker resumeSectionChunker,
            CandidateRepository candidateRepository,
            KeywordIndexPort keywordIndexPort,
            ResumeVectorPort resumeVectorPort
    ) {
        this.pathSandboxGuard = pathSandboxGuard;
        this.documentParserPort = documentParserPort;
        this.metaDataExtractor = metaDataExtractor;
        this.resumeSectionChunker = resumeSectionChunker;
        this.candidateRepository = candidateRepository;
        this.keywordIndexPort = keywordIndexPort;
        this.resumeVectorPort = resumeVectorPort;
    }

    /**
     * Ingests a single resume file idempotently.
     *
     * @return true if ingested, false if skipped as duplicate (RET-06).
     */
    public boolean ingestFile(String requestedPath) {
        // 1. Sandbox security check (SEC-01)
        Path safePath = pathSandboxGuard.resolveSafe(requestedPath);

        // 2. Parse file into clean text (throws ResumeParsingException on 0-byte / corrupt / blank files)
        ParsedResume parsed = documentParserPort.parse(safePath);

        // 3. Idempotent duplicate check via SHA-256 content hash (RET-06)
        String rawTextHash = metaDataExtractor.computeSha256(parsed.fullText());
        if (candidateRepository.existsByRawTextHash(rawTextHash)) {
            log.info("Skipping duplicate resume (hash already exists): {}", safePath.getFileName());
            return false;
        }

        // 4. Extract structured metadata
        double yearsOfExperience = metaDataExtractor.extractYearsOfExperience(parsed.fullText());
        List<String> normalizedSkills = extractNormalizedSkills(parsed.fullText());

        // 5. Persist CandidateEntity to get the generated UUID id
        String fallbackName = safePath.getFileName().toString().replaceFirst("\\.[^.]+$", "");
        CandidateEntity candidate = CandidateEntity.builder()
                .name(parsed.metadata().getOrDefault("author", fallbackName))
                .filepath(safePath.toString())
                .rawTextHash(rawTextHash)
                .totalExperience(yearsOfExperience)
                .skills(normalizedSkills)
                .createdAt(Instant.now())
                .build();
        CandidateEntity saved = candidateRepository.save(candidate);
        String candidateId = saved.getId();

        // 6. Chunk by section headings with deterministic IDs (DOC-02)
        List<ResumeChunk> chunks = resumeSectionChunker.chunk(
                candidateId,
                parsed.fullText(),
                yearsOfExperience,
                normalizedSkills
        );

        // 7. Index chunks into both BM25 (Keyword) and pgvector (Semantic); roll back orphan DB row on failure
        try {
            for (ResumeChunk chunk : chunks) {
                keywordIndexPort.indexChunk(chunk);
            }
            resumeVectorPort.indexChunks(chunks);
        } catch (RuntimeException e) {
            log.error("Indexing failed for candidate {} ({}); rolling back DB & BM25 entries", candidateId, safePath.getFileName(), e);
            try {
                keywordIndexPort.removeCandidate(candidateId);
            } catch (RuntimeException ignored) {
                // Best-effort cleanup
            }
            candidateRepository.deleteById(candidateId);
            throw e;
        }

        log.info("Ingested candidate {} ({} chunks) from {}", candidateId, chunks.size(), safePath.getFileName());
        return true;
    }

    /**
     * Rehydrates the in-memory Lucene BM25 index (and repairs missing/outdated vector chunks or
     * date-range experience values) from persisted CandidateEntity records on startup.
     */
    public int rehydrateIndexes() {
        List<CandidateEntity> candidates = candidateRepository.findAllWithSkills();
        int rehydrated = 0;

        for (CandidateEntity candidate : candidates) {
            String filepath = candidate.getFilepath();
            if (filepath == null || filepath.isBlank()) {
                continue;
            }
            Path path = Path.of(filepath);
            if (!Files.isRegularFile(path)) {
                log.warn("Skipping index rehydration for {} — file missing: {}", candidate.getId(), filepath);
                continue;
            }
            try {
                ParsedResume parsed = documentParserPort.parse(path);
                double computedYears = metaDataExtractor.extractYearsOfExperience(parsed.fullText());
                double effectiveYears = Math.max(candidate.getTotalExperience(), computedYears);
                List<String> normalizedSkills = extractNormalizedSkills(parsed.fullText());

                boolean changed = false;
                if (effectiveYears > candidate.getTotalExperience()) {
                    candidate.setTotalExperience(effectiveYears);
                    changed = true;
                }
                if (normalizedSkills.size() > (candidate.getSkills() == null ? 0 : candidate.getSkills().size())) {
                    candidate.setSkills(new ArrayList<>(normalizedSkills));
                    changed = true;
                }
                if (changed) {
                    candidateRepository.save(candidate);
                }

                List<ResumeChunk> chunks = resumeSectionChunker.chunk(
                        candidate.getId(),
                        parsed.fullText(),
                        effectiveYears,
                        normalizedSkills
                );

                keywordIndexPort.removeCandidate(candidate.getId());
                for (ResumeChunk chunk : chunks) {
                    keywordIndexPort.indexChunk(chunk);
                }
                try {
                    resumeVectorPort.indexChunks(chunks);
                } catch (RuntimeException vecEx) {
                    log.warn("Vector rehydration skipped for {} (embedding endpoint unavailable?): {}",
                            candidate.getId(), vecEx.getMessage());
                }
                rehydrated++;
            } catch (RuntimeException e) {
                log.warn("Failed to rehydrate candidate {} from {}: {}", candidate.getId(), filepath, e.getMessage());
            }
        }

        log.info("Rehydrated {} persisted candidate(s) into search indexes.", rehydrated);
        return rehydrated;
    }

    /**
     * Ingests all regular files inside a folder without letting one bad file crash the batch (DOC-01).
     */
    public IngestionReport ingestDirectory(String requestedDirPath) {
        Path safeDir = pathSandboxGuard.resolveSafe(requestedDirPath);

        int ingested = 0;
        int skippedDuplicates = 0;
        List<String> failedFiles = new ArrayList<>();

        try (Stream<Path> paths = Files.list(safeDir)) {
            List<Path> files = paths
                    .filter(Files::isRegularFile)
                    .sorted()
                    .toList();

            for (Path file : files) {
                try {
                    boolean added = ingestFile(file.toString());
                    if (added) {
                        ingested++;
                    } else {
                        skippedDuplicates++;
                    }
                } catch (ResumeParsingException e) {
                    // Catch per file so one corrupt PDF doesn't abort the remaining 99 resumes
                    log.warn("Skipping unreadable resume {}: {}", file.getFileName(), e.getMessage());
                    failedFiles.add(file.getFileName().toString());
                } catch (SecurityException e) {
                    log.warn("Blocked unsafe path {}: {}", file, e.getMessage());
                    failedFiles.add(file.getFileName().toString());
                }
            }
        } catch (IOException e) {
            throw new ResumeStorageException("Failed to list directory: " + safeDir, e);
        }

        return new IngestionReport(ingested, skippedDuplicates, failedFiles.size(), failedFiles);
    }

    // Use (?<![a-z0-9]) and (?![a-z0-9]) instead of \b so "c++", "c#", "node.js", "react.js" match cleanly!
    private static final List<String> KNOWN_SKILLS = List.of(
            "java", "kotlin", "python", "javascript", "typescript", "go", "rust",
            "c++", "c#", "f#",
            "spring boot", "spring-boot", "springboot", "spring ai", "micronaut",
            "react.js", "reactjs", "react",
            "node.js", "nodejs", "vue.js", "vuejs", "vue", "next.js", "nextjs", "express.js",
            "kafka", "rabbitmq", "rabbit mq", "rabbit-mq", "activemq", "active mq", "active-mq",
            "postgresql", "postgres", "mysql", "oracle", "mssql", "mongodb", "redis", "pgvector",
            "docker", "kubernetes", "k8s", "linux", "git", "maven", "gradle",
            "aws", "azure", "gcp", "terraform",
            "lucene", "langchain4j", "rest", "graphql", "grpc", "sql", "microservices"
    );

    private static final Pattern SKILL_PATTERN = buildSkillPattern(KNOWN_SKILLS);

    private static Pattern buildSkillPattern(List<String> skills) {
        // Sort longest-first so "spring boot" / "react.js" match before "react" or "spring"
        String alternation = skills.stream()
                .sorted((a, b) -> Integer.compare(b.length(), a.length()))
                .map(Pattern::quote)
                .collect(Collectors.joining("|"));

        return Pattern.compile(
                "(?<![a-zA-Z0-9])(?:" + alternation + ")(?![a-zA-Z0-9])",
                Pattern.CASE_INSENSITIVE
        );
    }

    private List<String> extractNormalizedSkills(String fullText) {
        if (fullText == null || fullText.isBlank()) {
            return List.of();
        }

        Set<String> normalized = new LinkedHashSet<>();
        Matcher matcher = SKILL_PATTERN.matcher(fullText);

        while (matcher.find()) {
            String skill = metaDataExtractor.normalizeSkill(matcher.group());
            if (!skill.isBlank()) {
                normalized.add(skill);
            }
        }

        return List.copyOf(normalized);
    }
}
