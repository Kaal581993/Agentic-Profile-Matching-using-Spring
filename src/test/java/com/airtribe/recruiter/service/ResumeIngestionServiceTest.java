package com.airtribe.recruiter.service;

import com.airtribe.recruiter.domain.model.IngestionReport;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ResumeIngestionServiceTest {

    @TempDir
    Path tempDir;

    @Mock
    private DocumentParserPort parser;

    @Mock
    private CandidateRepository candidateRepository;

    @Mock
    private KeywordIndexPort keywordIndex;

    @Mock
    private ResumeVectorPort vectorIndex;

    private ResumeIngestionService service;

    @BeforeEach
    void setUp() {
        service = new ResumeIngestionService(
                new PathSandboxGuard(tempDir.toString()),
                parser,
                new MetaDataExtractor(),
                new ResumeSectionChunker(),
                candidateRepository,
                keywordIndex,
                vectorIndex
        );
    }

    @Test
    void ingestFile_validResume_persistsCandidateExtractsSkillsAndIndexesBothStores() throws Exception {
        // Arrange
        Path resume = tempDir.resolve("priya_sharma.pdf");
        String text = "Summary\n5.5 years experience in React.js, Spring Boot, C++, C#, Node.js, and AWS.";
        Files.writeString(resume, text);

        when(parser.parse(resume.toRealPath()))
                .thenReturn(new ParsedResume(resume.toString(), text, Map.of("author", "Priya Sharma")));
        when(candidateRepository.existsByRawTextHash(any())).thenReturn(false);
        when(candidateRepository.save(any(CandidateEntity.class))).thenAnswer(inv -> {
            CandidateEntity c = inv.getArgument(0);
            c.setId("cand-priya-1");
            return c;
        });
        ArgumentCaptor<CandidateEntity> savedCaptor = ArgumentCaptor.forClass(CandidateEntity.class);

        // Act
        boolean ingested = service.ingestFile("priya_sharma.pdf");

        // Assert
        assertThat(ingested).isTrue();
        verify(candidateRepository).save(savedCaptor.capture());
        CandidateEntity saved = savedCaptor.getValue();
        assertThat(saved.getName()).isEqualTo("Priya Sharma");
        assertThat(saved.getTotalExperience()).isEqualTo(5.5);
        assertThat(saved.getSkills()).contains("react", "c++", "c#", "nodejs", "aws");
        assertThat(saved.getRawTextHash()).hasSize(64);
        verify(keywordIndex, atLeastOnce()).indexChunk(any());
        verify(vectorIndex, times(1)).indexChunks(anyList());
    }

    @Test
    void ingestFile_noAuthorMetadata_fallsBackToFilenameWithoutExtension() throws Exception {
        // Arrange
        Path resume = tempDir.resolve("alex-dev.txt");
        Files.writeString(resume, "4 years Java and PostgreSQL");

        when(parser.parse(resume.toRealPath()))
                .thenReturn(new ParsedResume(resume.toString(), "4 years Java and PostgreSQL", Map.of()));
        when(candidateRepository.existsByRawTextHash(any())).thenReturn(false);
        when(candidateRepository.save(any(CandidateEntity.class))).thenAnswer(inv -> {
            CandidateEntity c = inv.getArgument(0);
            c.setId("cand-alex-1");
            return c;
        });
        ArgumentCaptor<CandidateEntity> savedCaptor = ArgumentCaptor.forClass(CandidateEntity.class);

        // Act
        boolean ingested = service.ingestFile("alex-dev.txt");

        // Assert
        assertThat(ingested).isTrue();
        verify(candidateRepository).save(savedCaptor.capture());
        assertThat(savedCaptor.getValue().getName()).isEqualTo("alex-dev");
    }

    @Test
    void ingestFile_duplicateContentHash_skipsPersistenceAndIndexing() throws Exception {
        // Arrange
        Path resume = tempDir.resolve("alice_v2.txt");
        Files.writeString(resume, "Alice\n5 years experience");
        when(parser.parse(any())).thenReturn(new ParsedResume(resume.toString(), "Alice\n5 years experience", Map.of()));
        when(candidateRepository.existsByRawTextHash(any())).thenReturn(true);

        // Act
        boolean ingested = service.ingestFile("alice_v2.txt");

        // Assert
        assertThat(ingested).isFalse();
        verify(candidateRepository, never()).save(any());
        verify(keywordIndex, never()).indexChunk(any());
        verify(vectorIndex, never()).indexChunks(anyList());
    }

    @Test
    void ingestFile_corruptDocument_propagatesParsingExceptionWithoutSaving() throws Exception {
        // Arrange
        Path bad = tempDir.resolve("broken.pdf");
        Files.writeString(bad, "not a pdf");
        when(parser.parse(bad.toRealPath())).thenThrow(new ResumeParsingException("Corrupt PDF"));

        // Act / Assert
        assertThatThrownBy(() -> service.ingestFile("broken.pdf"))
                .isInstanceOf(ResumeParsingException.class)
                .hasMessageContaining("Corrupt PDF");
        verify(candidateRepository, never()).save(any());
        verify(keywordIndex, never()).indexChunk(any());
        verify(vectorIndex, never()).indexChunks(anyList());
    }

    @Test
    void ingestFile_pathTraversalOutsideSandbox_throwsSecurityException() {
        // Arrange / Act / Assert
        assertThatThrownBy(() -> service.ingestFile("../../etc/passwd"))
                .isInstanceOf(SecurityException.class);
        verify(candidateRepository, never()).save(any());
    }

    @Test
    void ingestDirectory_mixedBatch_countsIngestedDuplicatesAndFailures() throws Exception {
        // Arrange
        Path good = tempDir.resolve("1-good.txt");
        Path duplicate = tempDir.resolve("2-dup.txt");
        Path corrupt = tempDir.resolve("3-corrupt.pdf");
        Files.writeString(good, "Summary\nJava Spring developer with 4 years experience");
        Files.writeString(duplicate, "Summary\nAlready indexed resume");
        Files.writeString(corrupt, "broken");

        when(parser.parse(good.toRealPath()))
                .thenReturn(new ParsedResume(good.toString(), "Summary\nJava Spring developer with 4 years experience", Map.of()));
        when(parser.parse(duplicate.toRealPath()))
                .thenReturn(new ParsedResume(duplicate.toString(), "Summary\nAlready indexed resume", Map.of()));
        when(parser.parse(corrupt.toRealPath()))
                .thenThrow(new ResumeParsingException("Corrupt PDF"));

        String dupHash = new MetaDataExtractor().computeSha256("Summary\nAlready indexed resume");
        when(candidateRepository.existsByRawTextHash(any())).thenReturn(false);
        when(candidateRepository.existsByRawTextHash(dupHash)).thenReturn(true);
        when(candidateRepository.save(any(CandidateEntity.class))).thenAnswer(inv -> {
            CandidateEntity c = inv.getArgument(0);
            c.setId("cand-uuid-1");
            return c;
        });

        // Act
        IngestionReport report = service.ingestDirectory(".");

        // Assert
        assertThat(report.ingestedCount()).isEqualTo(1);
        assertThat(report.skippedDuplicatesCount()).isEqualTo(1);
        assertThat(report.failedCount()).isEqualTo(1);
        assertThat(report.failedFiles()).containsExactly("3-corrupt.pdf");
        verify(keywordIndex, times(1)).indexChunk(any());
        verify(vectorIndex, times(1)).indexChunks(anyList());
    }

    @Test
    void ingestDirectory_emptyFolder_returnsZeroCounts() {
        // Arrange / Act
        IngestionReport report = service.ingestDirectory(".");

        // Assert
        assertThat(report.ingestedCount()).isZero();
        assertThat(report.skippedDuplicatesCount()).isZero();
        assertThat(report.failedCount()).isZero();
        assertThat(report.failedFiles()).isEmpty();
    }

    @Test
    void ingestDirectory_nonExistentFolder_throwsResumeStorageException() {
        // Arrange / Act / Assert
        assertThatThrownBy(() -> service.ingestDirectory("missing-subfolder"))
                .isInstanceOf(ResumeStorageException.class)
                .hasMessageContaining("Failed to list directory");
    }
}
