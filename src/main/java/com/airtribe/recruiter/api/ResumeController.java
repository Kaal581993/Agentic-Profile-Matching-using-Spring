package com.airtribe.recruiter.api;

import com.airtribe.recruiter.api.dto.ResumeDtos.CandidateSummary;
import com.airtribe.recruiter.api.dto.ResumeDtos.IngestDirectoryRequest;
import com.airtribe.recruiter.api.dto.ResumeDtos.TextResumeRequest;
import com.airtribe.recruiter.domain.model.IngestionReport;
import com.airtribe.recruiter.domain.port.ResumeParsingException;
import com.airtribe.recruiter.entities.CandidateEntity;
import com.airtribe.recruiter.exception.InvalidRequestException;
import com.airtribe.recruiter.exception.ResumeStorageException;
import com.airtribe.recruiter.infrastructure.security.PathSandboxGuard;
import com.airtribe.recruiter.repository.CandidateRepository;
import com.airtribe.recruiter.service.ResumeIngestionService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/resumes")
public class ResumeController {

    private static final Logger log = LoggerFactory.getLogger(ResumeController.class);
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".pdf", ".docx", ".txt", ".md");

    private final ResumeIngestionService resumeIngestionService;
    private final PathSandboxGuard pathSandboxGuard;
    private final CandidateRepository candidateRepository;

    public ResumeController(
            ResumeIngestionService resumeIngestionService,
            PathSandboxGuard pathSandboxGuard,
            CandidateRepository candidateRepository
    ) {
        this.resumeIngestionService = resumeIngestionService;
        this.pathSandboxGuard = pathSandboxGuard;
        this.candidateRepository = candidateRepository;
    }

    @GetMapping
    public List<CandidateSummary> listResumes() {
        return candidateRepository.findAllWithSkills().stream()
                .sorted(Comparator.comparing(
                        CandidateEntity::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .map(this::toSummary)
                .toList();
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public IngestionReport uploadResumes(@RequestParam("files") MultipartFile[] files) {
        if (files == null || files.length == 0) {
            throw new InvalidRequestException("At least one resume file is required.");
        }

        int ingested = 0;
        int skippedDuplicates = 0;
        List<String> failedFiles = new ArrayList<>();

        for (MultipartFile file : files) {
            String rawName = (file == null) ? null : file.getOriginalFilename();
            String safeBaseName = sanitizeBasename(rawName);
            if (file == null || file.isEmpty() || safeBaseName.isBlank()) {
                failedFiles.add(safeBaseName.isBlank() ? "unnamed-file" : safeBaseName);
                continue;
            }

            if (!hasAllowedExtension(safeBaseName)) {
                log.warn("Rejected unsupported resume extension: {}", safeBaseName);
                failedFiles.add(safeBaseName);
                continue;
            }

            Path savedPath = null;
            boolean createdUniqueCopy = false;
            try {
                Path rootDir = pathSandboxGuard.getRootDir();
                Files.createDirectories(rootDir);

                Path candidatePath = pathSandboxGuard.resolveSafe(safeBaseName);
                String targetName = safeBaseName;
                if (Files.exists(candidatePath)) {
                    targetName = appendShortSuffix(safeBaseName);
                    candidatePath = pathSandboxGuard.resolveSafe(targetName);
                    createdUniqueCopy = true;
                }

                Files.write(candidatePath, file.getBytes());
                savedPath = candidatePath;

                boolean added = resumeIngestionService.ingestFile(targetName);
                if (added) {
                    ingested++;
                } else {
                    skippedDuplicates++;
                    if (createdUniqueCopy) {
                        Files.deleteIfExists(savedPath);
                    }
                }
            } catch (ResumeParsingException | SecurityException | IOException ex) {
                log.warn("Failed to upload/ingest resume {}: {}", safeBaseName, ex.getMessage());
                deleteQuietly(savedPath);
                failedFiles.add(safeBaseName);
            }
        }

        return new IngestionReport(ingested, skippedDuplicates, failedFiles.size(), failedFiles);
    }

    @PostMapping(value = "/text", consumes = MediaType.APPLICATION_JSON_VALUE)
    public IngestionReport uploadTextResume(@Valid @RequestBody TextResumeRequest request) {
        String slug = request.name().trim()
                .replaceAll("[^a-zA-Z0-9._-]+", "-")
                .replaceAll("^-+|-+$", "");
        if (slug.isBlank()) {
            slug = "pasted-resume";
        }
        String fileName = slug.toLowerCase(Locale.ROOT).endsWith(".txt") ? slug : slug + ".txt";

        Path savedPath = null;
        boolean createdUniqueCopy = false;
        try {
            Path rootDir = pathSandboxGuard.getRootDir();
            Files.createDirectories(rootDir);

            Path candidatePath = pathSandboxGuard.resolveSafe(fileName);
            String targetName = fileName;
            if (Files.exists(candidatePath)) {
                targetName = appendShortSuffix(fileName);
                candidatePath = pathSandboxGuard.resolveSafe(targetName);
                createdUniqueCopy = true;
            }

            Files.writeString(candidatePath, request.content(), StandardCharsets.UTF_8);
            savedPath = candidatePath;

            boolean added = resumeIngestionService.ingestFile(targetName);
            if (added) {
                return new IngestionReport(1, 0, 0, List.of());
            }
            if (createdUniqueCopy) {
                Files.deleteIfExists(savedPath);
            }
            return new IngestionReport(0, 1, 0, List.of());
        } catch (ResumeParsingException | SecurityException ex) {
            deleteQuietly(savedPath);
            return new IngestionReport(0, 0, 1, List.of(fileName));
        } catch (IOException ex) {
            deleteQuietly(savedPath);
            throw new ResumeStorageException("Failed to persist pasted resume: " + fileName, ex);
        }
    }

    @PostMapping("/ingest-dir")
    public IngestionReport ingestDirectory(@Valid @RequestBody(required = false) IngestDirectoryRequest request) {
        String dir = (request == null || request.directoryPath() == null || request.directoryPath().isBlank())
                ? "."
                : request.directoryPath().trim();
        return resumeIngestionService.ingestDirectory(dir);
    }

    private CandidateSummary toSummary(CandidateEntity entity) {
        return new CandidateSummary(
                entity.getId(),
                entity.getName(),
                entity.getTotalExperience(),
                entity.getSkills(),
                entity.getRawTextHash(),
                entity.getCreatedAt()
        );
    }

    static String sanitizeBasename(String rawName) {
        if (rawName == null) {
            return "";
        }
        String normalized = rawName.replace('\0', '_').replace('\\', '/');
        int lastSlash = normalized.lastIndexOf('/');
        String base = (lastSlash >= 0) ? normalized.substring(lastSlash + 1) : normalized;
        base = base.trim();
        if (base.equals(".") || base.equals("..")) {
            return "";
        }
        return base;
    }

    private static boolean hasAllowedExtension(String filename) {
        String lower = filename.toLowerCase(Locale.ROOT);
        return ALLOWED_EXTENSIONS.stream().anyMatch(lower::endsWith);
    }

    private static String appendShortSuffix(String filename) {
        String shortId = UUID.randomUUID().toString().substring(0, 8);
        int dot = filename.lastIndexOf('.');
        if (dot <= 0) {
            return filename + "-" + shortId;
        }
        return filename.substring(0, dot) + "-" + shortId + filename.substring(dot);
    }

    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // Best-effort cleanup for invalid/corrupt uploads
        }
    }
}
