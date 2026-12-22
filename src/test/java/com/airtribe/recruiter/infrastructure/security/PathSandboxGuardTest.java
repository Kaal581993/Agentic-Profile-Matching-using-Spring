package com.airtribe.recruiter.infrastructure.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class PathSandboxGuardTest {

    @TempDir
    Path tempDir;

    @Test
    void blocksTraversalAbsoluteAndNullBytePaths() {
        PathSandboxGuard guard = new PathSandboxGuard(tempDir.toString());

        assertThrows(SecurityException.class, () -> guard.resolveSafe("../../etc/passwd"));
        assertThrows(SecurityException.class, () -> guard.resolveSafe("/etc/hosts"));
        assertThrows(SecurityException.class, () -> guard.resolveSafe("sub/../../secret.txt"));
        assertThrows(SecurityException.class, () -> guard.resolveSafe("a\0b.pdf"));
        assertThrows(SecurityException.class, () -> guard.resolveSafe("   "));
        assertThrows(SecurityException.class, () -> guard.resolveSafe(null));
    }

    @Test
    void allowsValidRelativePath() throws Exception {
        PathSandboxGuard guard = new PathSandboxGuard(tempDir.toString());
        Path validFile = tempDir.resolve("alice.pdf");
        Files.createFile(validFile);

        Path resolved = guard.resolveSafe("alice.pdf");
        assertEquals(validFile.toRealPath(), resolved);
    }

    @Test
    void blocksSymlinkEscape() throws Exception {
        PathSandboxGuard guard = new PathSandboxGuard(tempDir.toString());
        Path outsideFile = Files.createTempFile("outside-secret-", ".txt");
        Path symlinkInside = tempDir.resolve("innocent.pdf");
        Files.createSymbolicLink(symlinkInside, outsideFile);

        try {
            assertThrows(SecurityException.class, () -> guard.resolveSafe("innocent.pdf"));
        } finally {
            Files.deleteIfExists(outsideFile);
        }
    }
}
