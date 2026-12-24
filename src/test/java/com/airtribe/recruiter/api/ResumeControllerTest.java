package com.airtribe.recruiter.api;

import com.airtribe.recruiter.api.dto.ResumeDtos.CandidateSummary;
import com.airtribe.recruiter.api.dto.ResumeDtos.IngestDirectoryRequest;
import com.airtribe.recruiter.api.dto.ResumeDtos.TextResumeRequest;
import com.airtribe.recruiter.domain.model.IngestionReport;
import com.airtribe.recruiter.domain.port.ResumeParsingException;
import com.airtribe.recruiter.entities.CandidateEntity;
import com.airtribe.recruiter.exception.InvalidRequestException;
import com.airtribe.recruiter.infrastructure.security.PathSandboxGuard;
import com.airtribe.recruiter.repository.CandidateRepository;
import com.airtribe.recruiter.service.ResumeIngestionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ResumeControllerTest {

    @TempDir
    Path tempDir;

    private ResumeIngestionService ingestionService;
    private CandidateRepository candidateRepository;
    private PathSandboxGuard pathSandboxGuard;
    private ResumeController controller;

    @BeforeEach
    void setUp() {
        ingestionService = mock(ResumeIngestionService.class);
        candidateRepository = mock(CandidateRepository.class);
        pathSandboxGuard = new PathSandboxGuard(tempDir.toString());
        controller = new ResumeController(ingestionService, pathSandboxGuard, candidateRepository);
    }

    @Test
    void uploadValidResumesWritesInsideSandboxAndReturnsReport() {
        when(ingestionService.ingestFile(anyString())).thenReturn(true);

        MultipartFile pdf = new MockMultipartFile(
                "files", "alice.pdf", "application/pdf", "%PDF-1.4 sample".getBytes(StandardCharsets.UTF_8)
        );
        MultipartFile txt = new MockMultipartFile(
                "files", "bob.txt", "text/plain", "Bob Java 5 years".getBytes(StandardCharsets.UTF_8)
        );

        IngestionReport report = controller.uploadResumes(new MultipartFile[]{pdf, txt});

        assertThat(report.ingestedCount()).isEqualTo(2);
        assertThat(report.skippedDuplicatesCount()).isZero();
        assertThat(report.failedCount()).isZero();
        assertThat(Files.exists(tempDir.resolve("alice.pdf"))).isTrue();
        assertThat(Files.exists(tempDir.resolve("bob.txt"))).isTrue();
    }

    @Test
    void uploadDuplicateIncrementsSkippedAndRemovesRedundantCopy() throws Exception {
        Files.writeString(tempDir.resolve("alice.txt"), "Alice Java 4 years");
        when(ingestionService.ingestFile(anyString())).thenReturn(false);

        MultipartFile duplicate = new MockMultipartFile(
                "files", "alice.txt", "text/plain", "Alice Java 4 years".getBytes(StandardCharsets.UTF_8)
        );

        IngestionReport report = controller.uploadResumes(new MultipartFile[]{duplicate});

        assertThat(report.ingestedCount()).isZero();
        assertThat(report.skippedDuplicatesCount()).isEqualTo(1);
        assertThat(report.failedCount()).isZero();
        try (var list = Files.list(tempDir)) {
            assertThat(list.count()).isEqualTo(1);
        }
    }

    @Test
    void uploadDisallowedExtensionIsRejectedWithoutWritingFile() {
        MultipartFile exe = new MockMultipartFile(
                "files", "malware.exe", "application/octet-stream", "MZ".getBytes(StandardCharsets.UTF_8)
        );

        IngestionReport report = controller.uploadResumes(new MultipartFile[]{exe});

        assertThat(report.ingestedCount()).isZero();
        assertThat(report.failedCount()).isEqualTo(1);
        assertThat(report.failedFiles()).containsExactly("malware.exe");
        assertThat(Files.exists(tempDir.resolve("malware.exe"))).isFalse();
        verify(ingestionService, never()).ingestFile(anyString());
    }

    @Test
    void uploadPathTraversalFilenameIsSanitizedToSandboxBasename() {
        when(ingestionService.ingestFile("evil.pdf")).thenReturn(true);

        MultipartFile traversal = new MockMultipartFile(
                "files", "../../evil.pdf", "application/pdf", "%PDF-1.4".getBytes(StandardCharsets.UTF_8)
        );

        IngestionReport report = controller.uploadResumes(new MultipartFile[]{traversal});

        assertThat(report.ingestedCount()).isEqualTo(1);
        assertThat(Files.exists(tempDir.resolve("evil.pdf"))).isTrue();
        assertThat(Files.exists(tempDir.getParent().getParent().resolve("evil.pdf"))).isFalse();
    }

    @Test
    void uploadCorruptFileCleansUpAndReportsFailure() {
        when(ingestionService.ingestFile("corrupt.pdf"))
                .thenThrow(new ResumeParsingException("Corrupt PDF"));

        MultipartFile corrupt = new MockMultipartFile(
                "files", "corrupt.pdf", "application/pdf", "bad-bytes".getBytes(StandardCharsets.UTF_8)
        );

        IngestionReport report = controller.uploadResumes(new MultipartFile[]{corrupt});

        assertThat(report.ingestedCount()).isZero();
        assertThat(report.failedCount()).isEqualTo(1);
        assertThat(report.failedFiles()).containsExactly("corrupt.pdf");
        assertThat(Files.exists(tempDir.resolve("corrupt.pdf"))).isFalse();
    }

    @Test
    void uploadEmptyArrayThrowsBadRequest() {
        assertThatThrownBy(() -> controller.uploadResumes(new MultipartFile[]{}))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void uploadTextResumePersistsTxtFileAndIngests() throws Exception {
        when(ingestionService.ingestFile(anyString())).thenReturn(true);

        IngestionReport report = controller.uploadTextResume(
                new TextResumeRequest("Priya Sharma", "5 years React TypeScript GraphQL experience")
        );

        assertThat(report.ingestedCount()).isEqualTo(1);
        assertThat(Files.exists(tempDir.resolve("Priya-Sharma.txt"))).isTrue();
        assertThat(Files.readString(tempDir.resolve("Priya-Sharma.txt")))
                .contains("React TypeScript GraphQL");
    }

    @Test
    void ingestDirectoryDefaultsToSandboxRoot() {
        IngestionReport expected = new IngestionReport(3, 1, 0, List.of());
        when(ingestionService.ingestDirectory(".")).thenReturn(expected);

        IngestionReport result = controller.ingestDirectory(new IngestDirectoryRequest(" "));

        assertThat(result).isEqualTo(expected);
        verify(ingestionService).ingestDirectory(".");
    }

    @Test
    void listResumesReturnsSummariesSortedNewestFirstWithoutFilepath() {
        CandidateEntity older = CandidateEntity.builder()
                .id("c-1")
                .name("Older Candidate")
                .filepath("/secret/server/path/older.pdf")
                .rawTextHash("hash-1")
                .totalExperience(3.0)
                .skills(List.of("java"))
                .createdAt(Instant.parse("2026-01-01T00:00:00Z"))
                .build();
        CandidateEntity newer = CandidateEntity.builder()
                .id("c-2")
                .name("Newer Candidate")
                .filepath("/secret/server/path/newer.pdf")
                .rawTextHash("hash-2")
                .totalExperience(5.5)
                .skills(List.of("react", "typescript"))
                .createdAt(Instant.parse("2026-02-01T00:00:00Z"))
                .build();
        when(candidateRepository.findAllWithSkills()).thenReturn(List.of(older, newer));

        List<CandidateSummary> summaries = controller.listResumes();

        assertThat(summaries).hasSize(2);
        assertThat(summaries.get(0).id()).isEqualTo("c-2");
        assertThat(summaries.get(0).skills()).containsExactly("react", "typescript");
        assertThat(summaries.get(1).id()).isEqualTo("c-1");
    }
}
