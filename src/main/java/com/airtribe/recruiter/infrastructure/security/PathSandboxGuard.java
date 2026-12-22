package com.airtribe.recruiter.infrastructure.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

@Component
public class PathSandboxGuard {

    private final Path rootDir;

    public PathSandboxGuard(
            @Value("${app.agent.resumes-root-dir:./data/resumes}") String rootDirPath
    ) {
        this.rootDir = Path.of(rootDirPath).toAbsolutePath().normalize();
    }

    public Path resolveSafe(String requestedPath) {
        // 1. Reject null, blank, or null-byte injection
        if (requestedPath == null || requestedPath.isBlank() || requestedPath.indexOf('\0') >= 0) {
            throw new SecurityException("Invalid path: null, blank, or contains null byte.");
        }

        try {
            // 2. Resolve against rootDir and collapse any ".." or "." segments
            Path candidate = rootDir.resolve(requestedPath).toAbsolutePath().normalize();

            // 3. First boundary check (catches ../../etc/passwd, /etc/hosts, sub/../../secret.txt)
            if (!candidate.startsWith(rootDir)) {
                throw new SecurityException("Path escapes sandbox root: " + requestedPath);
            }

            // 4. Symlink defense: if both exist on disk, verify real physical paths
            if (Files.exists(rootDir) && Files.exists(candidate)) {
                Path realRoot = rootDir.toRealPath();
                Path realCandidate = candidate.toRealPath();

                if (!realCandidate.startsWith(realRoot)) {
                    throw new SecurityException("Symlink escapes sandbox root: " + requestedPath);
                }
                return realCandidate;
            }

            return candidate;

        } catch (InvalidPathException | IOException e) {
            throw new SecurityException("Failed to safely resolve path: " + requestedPath, e);
        }
    }

    public Path getRootDir() {
        return rootDir;
    }
}
