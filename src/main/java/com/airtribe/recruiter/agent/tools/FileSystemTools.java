package com.airtribe.recruiter.agent.tools;

import com.airtribe.recruiter.domain.port.DocumentParserPort;
import com.airtribe.recruiter.domain.port.ParsedResume;
import com.airtribe.recruiter.domain.port.ResumeParsingException;
import com.airtribe.recruiter.infrastructure.security.PathSandboxGuard;
import com.airtribe.recruiter.infrastructure.security.PromptInjectionSanitizer;
import com.airtribe.recruiter.infrastructure.security.SanitizedText;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

@Component
public class FileSystemTools {

    private static final Logger log = LoggerFactory.getLogger(FileSystemTools.class);

    private final PathSandboxGuard pathSandboxGuard;
    private final DocumentParserPort documentParserPort;
    private final PromptInjectionSanitizer sanitizer;

    public FileSystemTools(
            PathSandboxGuard pathSandboxGuard,
            DocumentParserPort documentParserPort,
            PromptInjectionSanitizer sanitizer
    ) {
        this.pathSandboxGuard = pathSandboxGuard;
        this.documentParserPort = documentParserPort;
        this.sanitizer = sanitizer;
    }

    /**
     * Lists regular resume files inside a sandboxed directory (relative filenames only, sorted).
     */
    @Tool(description = "List available resume files inside the sandboxed resumes directory or a subdirectory.")
    public List<String> listResumes(
            @ToolParam(description = "Optional relative subdirectory path (leave blank or '.' for root).")
            String subDirectory
    ) {
        String target = (subDirectory == null || subDirectory.isBlank()) ? "." : subDirectory.trim();

        try {
            Path safeDir = pathSandboxGuard.resolveSafe(target);
            if (!Files.exists(safeDir) || !Files.isDirectory(safeDir)) {
                return List.of();
            }

            Path rootDir = pathSandboxGuard.getRootDir();
            try (Stream<Path> stream = Files.list(safeDir)) {
                return stream
                        .filter(Files::isRegularFile)
                        .map(path -> rootDir.relativize(path).toString().replace('\\', '/'))
                        .sorted()
                        .toList();
            }
        } catch (SecurityException e) {
            return List.of("ERROR: Access denied — path is outside the resumes sandbox.");
        } catch (IOException e) {
            return List.of("ERROR: Unable to read directory.");
        }
    }

    /**
     * Reads and parses a single resume file safely, returning sanitized text wrapped as untrusted data.
     */
    @Tool(description = "Read and extract clean text from a specific resume file inside the sandbox.")
    public String readResumeFile(
            @ToolParam(description = "Relative file path inside the resumes directory (e.g., 'alice.pdf').")
            String filePath
    ) {
        try {
            Path safePath = pathSandboxGuard.resolveSafe(filePath);
            if (!Files.exists(safePath) || !Files.isRegularFile(safePath)) {
                return "ERROR: Resume file not found: " + filePath;
            }

            ParsedResume parsed = documentParserPort.parse(safePath);
            SanitizedText sanitized = sanitizer.sanitize(parsed.fullText());

            if (sanitized.injectionDetected()) {
                log.warn("SECURITY_BLOCK: Prompt injection detected in {} matching rules {}",
                        safePath.getFileName(), sanitized.matchedPatterns());
            }

            String candidateId = safePath.getFileName().toString();
            return sanitizer.wrapUntrustedResume(candidateId, sanitized.cleanText());

        } catch (SecurityException e) {
            return "ERROR: Access denied — requested file path is not allowed.";
        } catch (ResumeParsingException e) {
            return "ERROR: Could not parse resume file: " + filePath;
        } catch (Exception e) {
            return "ERROR: Unexpected error while reading resume file.";
        }
    }

    /**
     * Searches filenames inside the sandbox using a case-insensitive substring match.
     */
    @Tool(description = "Search for resume filenames matching a case-insensitive substring inside the sandbox.")
    public List<String> searchFileMetadata(
            @ToolParam(description = "Case-insensitive filename substring to match (e.g., 'java' or '.pdf').")
            String namePattern
    ) {
        if (namePattern == null || namePattern.isBlank()) {
            return List.of();
        }

        String needle = namePattern.trim().toLowerCase(Locale.ROOT);
        Path rootDir = pathSandboxGuard.getRootDir();

        try {
            if (!Files.exists(rootDir) || !Files.isDirectory(rootDir)) {
                return List.of();
            }

            try (Stream<Path> stream = Files.walk(rootDir)) {
                return stream
                        .filter(Files::isRegularFile)
                        .filter(path -> {
                            try {
                                // Double-check symlinks never escape rootDir during recursive walk
                                pathSandboxGuard.resolveSafe(rootDir.relativize(path).toString());
                                return path.getFileName().toString().toLowerCase(Locale.ROOT).contains(needle);
                            } catch (SecurityException ex) {
                                return false;
                            }
                        })
                        .map(path -> rootDir.relativize(path).toString().replace('\\', '/'))
                        .sorted()
                        .toList();
            }
        } catch (IOException e) {
            return List.of("ERROR: Unable to search files in sandbox.");
        }
    }
}
