package com.airtribe.recruiter.infrastructure.parser;

import com.airtribe.recruiter.domain.model.ResumeChunk;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ResumeSectionChunkerTest {

    private final ResumeSectionChunker chunker = new ResumeSectionChunker();

    @Test
    void splitsBySectionsAndAssignsDeterministicIds() {
        String resume = """
                Alice Dev
                alice@example.com

                Summary
                Backend engineer focused on distributed systems.

                Technical Skills:
                Java, Spring Boot, Kafka, Postgres

                Work Experience
                Senior Engineer at Acme Corp (2021-2026)
                Built high-throughput payment services.
                """;

        List<ResumeChunk> chunks = chunker.chunk("cand-1", resume, 5.0, List.of("java", "spring boot", "kafka"));

        assertEquals(4, chunks.size());
        assertEquals("Header", chunks.get(0).sectionName());
        assertEquals("cand-1::0", chunks.get(0).chunkId());
        assertEquals("Summary", chunks.get(1).sectionName());
        assertEquals("Skills", chunks.get(2).sectionName());
        assertEquals("Experience", chunks.get(3).sectionName());
        assertEquals("cand-1::3", chunks.get(3).chunkId());
    }

    @Test
    void subSplitsOversizedSectionWithOverlap() {
        StringBuilder bigExp = new StringBuilder("Experience\n");
        for (int i = 1; i <= 900; i++) {
            bigExp.append("word").append(i).append(" ");
        }

        List<ResumeChunk> chunks = chunker.chunk("cand-2", bigExp.toString(), 8.0, List.of("java"));

        assertTrue(chunks.size() >= 3);
        assertEquals("Experience", chunks.get(0).sectionName());
        assertEquals("Experience", chunks.get(1).sectionName());
        assertEquals("cand-2::0", chunks.get(0).chunkId());
        assertEquals("cand-2::1", chunks.get(1).chunkId());
        // Verify overlap: end of chunk 0 appears at start of chunk 1
        assertTrue(chunks.get(0).text().contains("word360"));
        assertTrue(chunks.get(1).text().contains("word360"));
    }
}
