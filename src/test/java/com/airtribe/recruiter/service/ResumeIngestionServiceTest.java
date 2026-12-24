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

    @TempDir Path tempDir;

    @Mock private DocumentParserPort parser;
    @Mock private CandidateRepository candidateRepository;
    @Mock private KeywordIndexPort keywordIndex;
    @Mock private ResumeVectorPort vectorIndex;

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
    void ingestFile_validResume_persistsMetadataSkillsAndIndexesBothStores() throws Exception {
        // Arrange
        String text = "Summary\n5.5 years experience in React.js, Spring Boot, C++, C#, Node.js, and AWS.";
        stubParsed(writeResume("priya_sharma.pdf", text), text, Map.of("author", "Priya Sharma"));
        when(candidateRepository.existsByRawTextHash(any())).thenReturn(false);
        stubSaveAssigningId("cand-priya-1");
        ArgumentCaptor<CandidateEntity> saved = ArgumentCaptor.forClass(CandidateEntity.class);

        // Act
        boolean ingested = service.ingestFile("priya_sharma.pdf");

        // Assert
        assertThat(ingested).isTrue();
        verify(candidateRepository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("Priya Sharma");
        assertThat(saved.getValue().getTotalExperience()).isEqualTo(5.5);
        assertThat(saved.getValue().getSkills()).contains("react", "c++", "c#", "nodejs", "aws");
        assertThat(saved.getValue().getRawTextHash()).hasSize(64);
        verify(keywordIndex, atLeastOnce()).indexChunk(any());
        verify(vectorIndex, times(1)).indexChunks(anyList());
    }

    @Test
    void ingestFile_missingAuthorMetadata_fallsBackToFilename() throws Exception {
        // Arrange
        String text = "4 years Java and PostgreSQL";
        stubParsed(writeResume("alex-dev.txt", text), text, Map.of());
        when(candidateRepository.existsByRawTextHash(any())).thenReturn(false);
        stubSaveAssigningId("cand-alex-1");
        ArgumentCaptor<CandidateEntity> saved = ArgumentCaptor.forClass(CandidateEntity.class);

        // Act
        boolean ingested = service.ingestFile("alex-dev.txt");

        // Assert
        assertThat(ingested).isTrue();
        verify(candidateRepository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("alex-dev");
    }

    @Test
    void ingestFile_duplicateHash_skipsPersistenceAndIndexing() throws Exception {
        // Arrange
        stubParsed(writeResume("alice_v2.txt", "Alice\n5 years"), "Alice\n5 years", Map.of());
        when(candidateRepository.existsByRawTextHash(any())).thenReturn(true);

        // Act / Assert
        assertThat(service.ingestFile("alice_v2.txt")).isFalse();
        verify(candidateRepository, never()).save(any());
        verify(keywordIndex, never()).indexChunk(any());
        verify(vectorIndex, never()).indexChunks(anyList());
    }

    @Test
    void ingestFile_corruptDocument_propagatesParsingExceptionWithoutSaving() throws Exception {
        // Arrange
        Path bad = writeResume("broken.pdf", "not a pdf");
        when(parser.parse(bad)).thenThrow(new ResumeParsingException("Corrupt PDF"));

        // Act / Assert
        assertThatThrownBy(() -> service.ingestFile("broken.pdf"))
                .isInstanceOf(ResumeParsingException.class)
                .hasMessageContaining("Corrupt PDF");
        verify(candidateRepository, never()).save(any());
        verify(keywordIndex, never()).indexChunk(any());
        verify(vectorIndex, never()).indexChunks(anyList());
    }

    @Test
    void ingestFile_pathTraversal_throwsSecurityException() {
        // Act / Assert
        assertThatThrownBy(() -> service.ingestFile("../../etc/passwd")).isInstanceOf(SecurityException.class);
        verify(candidateRepository, never()).save(any());
    }

    @Test
    void ingestDirectory_mixedBatch_countsIngestedDuplicatesAndFailures() throws Exception {
        // Arrange
        String goodText = "Summary\nJava Spring developer with 4 years experience";
        String dupText = "Summary\nAlready indexed resume";
        stubParsed(writeResume("1-good.txt", goodText), goodText, Map.of());
        stubParsed(writeResume("2-dup.txt", dupText), dupText, Map.of());
        when(parser.parse(writeResume("3-corrupt.pdf", "broken"))).thenThrow(new ResumeParsingException("Corrupt PDF"));

        when(candidateRepository.existsByRawTextHash(any())).thenReturn(false);
        when(candidateRepository.existsByRawTextHash(new MetaDataExtractor().computeSha256(dupText))).thenReturn(true);
        stubSaveAssigningId("cand-uuid-1");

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
        // Act
        IngestionReport report = service.ingestDirectory(".");

        // Assert
        assertThat(report).isEqualTo(new IngestionReport(0, 0, 0, java.util.List.of()));
    }

    @Test
    void ingestDirectory_missingFolder_throwsResumeStorageException() {
        // Act / Assert
        assertThatThrownBy(() -> service.ingestDirectory("missing-subfolder"))
                .isInstanceOf(ResumeStorageException.class)
                .hasMessageContaining("Failed to list directory");
    }

    @Test
    void ingestFile_vectorIndexingFailure_rollsBackOrphanCandidateAndBm25() throws Exception {
        // Arrange
        String text = "Summary\n4 years Java, Active MQ, Rabbit MQ";
        stubParsed(writeResume("rollback.txt", text), text, Map.of());
        when(candidateRepository.existsByRawTextHash(any())).thenReturn(false);
        stubSaveAssigningId("cand-rollback-1");
        org.mockito.Mockito.doThrow(new RuntimeException("Embedding 404"))
                .when(vectorIndex).indexChunks(anyList());

        // Act / Assert
        assertThatThrownBy(() -> service.ingestFile("rollback.txt"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Embedding 404");
        verify(keywordIndex).removeCandidate("cand-rollback-1");
        verify(candidateRepository).deleteById("cand-rollback-1");
    }

    @Test
    void rehydrateIndexes_warmsBm25AndUpdatesExperienceFromDateRanges() throws Exception {
        // Arrange
        String text = "Experience\nJan 2022 – Mar 2024 Java, Active MQ, Rabbit MQ";
        Path file = writeResume("persisted.txt", text);
        CandidateEntity existing = CandidateEntity.builder()
                .id("cand-persisted-1")
                .name("Persisted")
                .filepath(file.toString())
                .rawTextHash("hash-1")
                .totalExperience(0.0)
                .skills(new java.util.ArrayList<>(java.util.List.of("java")))
                .build();
        when(candidateRepository.findAllWithSkills()).thenReturn(java.util.List.of(existing));
        when(parser.parse(file)).thenReturn(new ParsedResume(file.toString(), text, Map.of()));

        // Act
        int count = service.rehydrateIndexes();

        // Assert
        assertThat(count).isEqualTo(1);
        assertThat(existing.getTotalExperience()).isGreaterThanOrEqualTo(2.0);
        assertThat(existing.getSkills()).contains("java", "activemq", "rabbitmq");
        verify(candidateRepository).save(existing);
        verify(keywordIndex).removeCandidate("cand-persisted-1");
        verify(keywordIndex, atLeastOnce()).indexChunk(any());
        verify(vectorIndex, times(1)).indexChunks(anyList());
    }

    // ---- compact test fixtures ----

    private Path writeResume(String name, String content) throws Exception {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return file.toRealPath();
    }

    private void stubParsed(Path file, String text, Map<String, String> meta) {
        when(parser.parse(file)).thenReturn(new ParsedResume(file.toString(), text, meta));
    }

    private void stubSaveAssigningId(String id) {
        when(candidateRepository.save(any(CandidateEntity.class))).thenAnswer(inv -> {
            CandidateEntity c = inv.getArgument(0);
            c.setId(id);
            return c;
        });
    }
}
