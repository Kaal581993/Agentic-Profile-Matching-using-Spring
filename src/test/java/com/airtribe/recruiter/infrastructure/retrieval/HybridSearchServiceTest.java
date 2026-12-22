package com.airtribe.recruiter.infrastructure.retrieval;

import com.airtribe.recruiter.domain.model.CandidateMatch;
import com.airtribe.recruiter.domain.model.SearchHit;
import com.airtribe.recruiter.domain.port.KeywordIndexPort;
import com.airtribe.recruiter.domain.port.ResumeVectorPort;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HybridSearchServiceTest {

    @Test
    void fusesBothListsAndDeduplicatesByCandidate() {
        KeywordIndexPort bm25 = new KeywordIndexPort() {
            @Override public void indexChunk(com.airtribe.recruiter.domain.model.ResumeChunk chunk) {}
            @Override public void removeCandidate(String candidateId) {}
            @Override public List<SearchHit> search(String query, int topK, double minYears, List<String> requiredSkills) {
                return List.of(
                        new SearchHit("cand-A", "cand-A::0", "Java Spring", 10.0),
                        new SearchHit("cand-B", "cand-B::0", "Java Kafka", 8.0),
                        new SearchHit("cand-A", "cand-A::1", "Microservices", 6.0)
                );
            }
        };

        ResumeVectorPort vector = new ResumeVectorPort() {
            @Override public void indexChunks(List<com.airtribe.recruiter.domain.model.ResumeChunk> chunks) {}
            @Override public List<SearchHit> semanticSearch(String query, int topK, double minYears) {
                return List.of(
                        new SearchHit("cand-B", "cand-B::0", "Java Kafka", 0.92),
                        new SearchHit("cand-C", "cand-C::0", "Distributed systems", 0.85)
                );
            }
        };

        HybridSearchService service = new HybridSearchService(bm25, vector);
        List<CandidateMatch> results = service.search("Java microservices", 0.0, 10);

        // cand-B::0 appears in BOTH lists (BM25 rank 2 + Vector rank 1) -> highest RRF score!
        assertEquals(3, results.size());
        assertEquals("cand-B", results.get(0).candidateId());
        assertEquals("cand-A", results.get(1).candidateId());
        assertEquals(2, results.get(1).topChunks().size()); // both cand-A chunks kept
        assertEquals("cand-C", results.get(2).candidateId());
    }

    @Test
    void returnsEmptyListWhenNoHitsMatch() {
        KeywordIndexPort emptyBm25 = new KeywordIndexPort() {
            @Override public void indexChunk(com.airtribe.recruiter.domain.model.ResumeChunk chunk) {}
            @Override public void removeCandidate(String candidateId) {}
            @Override public List<SearchHit> search(String query, int topK, double minYears, List<String> requiredSkills) { return List.of(); }
        };
        ResumeVectorPort emptyVector = new ResumeVectorPort() {
            @Override public void indexChunks(List<com.airtribe.recruiter.domain.model.ResumeChunk> chunks) {}
            @Override public List<SearchHit> semanticSearch(String query, int topK, double minYears) { return List.of(); }
        };

        HybridSearchService service = new HybridSearchService(emptyBm25, emptyVector);
        assertTrue(service.search("Rust Kernel", 10.0, 10).isEmpty());
    }
}
