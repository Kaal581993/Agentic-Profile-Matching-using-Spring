package com.airtribe.recruiter.service;

import com.airtribe.recruiter.domain.model.IngestionReport;
import com.airtribe.recruiter.domain.port.DocumentParserPort;
import com.airtribe.recruiter.domain.port.KeywordIndexPort;
import com.airtribe.recruiter.domain.port.ParsedResume;
import com.airtribe.recruiter.domain.port.ResumeParsingException;
import com.airtribe.recruiter.domain.port.ResumeVectorPort;
import com.airtribe.recruiter.entities.CandidateEntity;
import com.airtribe.recruiter.infrastructure.parser.MetaDataExtractor;
import com.airtribe.recruiter.infrastructure.parser.ResumeSectionChunker;
import com.airtribe.recruiter.infrastructure.security.PathSandboxGuard;
import com.airtribe.recruiter.repository.CandidateRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ResumeIngestionServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void skipsDuplicateResumeByContentHash() throws Exception {
        Path resume = tempDir.resolve("alice_v2.txt");
        Files.writeString(resume, "Alice\n5 years experience");

        DocumentParserPort parser = mock(DocumentParserPort.class);
        CandidateRepository repo = mock(CandidateRepository.class);
        KeywordIndexPort keywordIndex = mock(KeywordIndexPort.class);
        ResumeVectorPort vectorIndex = mock(ResumeVectorPort.class);

        when(parser.parse(any())).thenReturn(new ParsedResume(resume.toString(), "Alice\n5 years experience", Map.of()));
        when(repo.existsByRawTextHash(any())).thenReturn(true);

        ResumeIngestionService service = new ResumeIngestionService(
            new PathSandboxGuard(tempDir.toString()),
            parser,
            new MetaDataExtractor(),
            new ResumeSectionChunker(),
            repo,
            keywordIndex,
            vectorIndex
        );

        boolean ingested = service.ingestFile("alice_v2.txt");

        assertThat(ingested).isFalse();
        verify(repo, never()).save(any());
        verify(keywordIndex, never()).indexChunk(any());
        verify(vectorIndex, never()).indexChunks(anyList());
    }

    @Test
    void batchIngestionSkipsCorruptFileAndContinuesRemainingResumes() throws Exception {
        Path good = tempDir.resolve("good.txt");
        Path bad = tempDir.resolve("corrupt.pdf");
        Files.writeString(good, "Summary\nJava Spring developer with 4 years experience");
        Files.writeString(bad, "broken");

        DocumentParserPort parser = mock(DocumentParserPort.class);
        CandidateRepository repo = mock(CandidateRepository.class);
        KeywordIndexPort keywordIndex = mock(KeywordIndexPort.class);
        ResumeVectorPort vectorIndex = mock(ResumeVectorPort.class);

        when(parser.parse(good.toRealPath()))
            .thenReturn(new ParsedResume(good.toString(), "Summary\nJava Spring developer with 4 years experience", Map.of()));
        when(parser.parse(bad.toRealPath()))
            .thenThrow(new ResumeParsingException("Corrupt PDF"));
        when(repo.existsByRawTextHash(any())).thenReturn(false);
        when(repo.save(any(CandidateEntity.class))).thenAnswer(inv -> {
            CandidateEntity c = inv.getArgument(0);
            c.setId("cand-uuid-1");
            return c;
        });

        ResumeIngestionService service = new ResumeIngestionService(
            new PathSandboxGuard(tempDir.toString()),
            parser,
            new MetaDataExtractor(),
            new ResumeSectionChunker(),
            repo,
            keywordIndex,
            vectorIndex
        );

        IngestionReport report = service.ingestDirectory(".");

        assertThat(report.ingestedCount()).isEqualTo(1);
        assertThat(report.skippedDuplicatesCount()).isZero();
        assertThat(report.failedCount()).isEqualTo(1);
        assertThat(report.failedFiles()).containsExactly("corrupt.pdf");
        verify(keywordIndex, times(1)).indexChunk(any());
        verify(vectorIndex, times(1)).indexChunks(anyList());
    }

    @Test
    void blocksPathTraversalOutsideSandbox() {
        ResumeIngestionService service = new ResumeIngestionService(
            new PathSandboxGuard(tempDir.toString()),
            mock(DocumentParserPort.class),
            new MetaDataExtractor(),
            new ResumeSectionChunker(),
            mock(CandidateRepository.class),
            mock(KeywordIndexPort.class),
            mock(ResumeVectorPort.class)
        );

        assertThatThrownBy(() -> service.ingestFile("../../etc/passwd"))
            .isInstanceOf(SecurityException.class);
    }
}
