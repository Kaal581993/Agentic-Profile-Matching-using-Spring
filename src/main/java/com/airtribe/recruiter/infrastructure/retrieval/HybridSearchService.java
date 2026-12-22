package com.airtribe.recruiter.infrastructure.retrieval;

import com.airtribe.recruiter.domain.model.CandidateMatch;
import com.airtribe.recruiter.domain.model.SearchHit;
import com.airtribe.recruiter.domain.port.KeywordIndexPort;
import com.airtribe.recruiter.domain.port.ResumeVectorPort;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class HybridSearchService {

    private static final double RRF_K = 60.0;
    private static final int FETCH_TOP_N = 30;
    private static final int DEFAULT_TOP_K = 10;
    private static final int MAX_CHUNKS_PER_CANDIDATE = 3;

    private final KeywordIndexPort keywordIndexPort;
    private final ResumeVectorPort resumeVectorPort;

    // Constructor injection — depends strictly on domain ports (DIP)
    public HybridSearchService(
            KeywordIndexPort keywordIndexPort,
            ResumeVectorPort resumeVectorPort
    ) {
        this.keywordIndexPort = keywordIndexPort;
        this.resumeVectorPort = resumeVectorPort;
    }

    public List<CandidateMatch> search(String query, double minYears) {
        return search(query, minYears, DEFAULT_TOP_K);
    }

    public List<CandidateMatch> search(String query, double minYears, int topK) {
        return search(query, minYears, List.of(), topK);
    }

    public List<CandidateMatch> search(String query, double minYears, List<String> requiredSkills, int topK) {
        if ((query == null || query.isBlank()) && (requiredSkills == null || requiredSkills.isEmpty()) || topK <= 0) {
            return List.of();
        }

        // 1. Fetch candidate chunk hits from both ports (with hard minYears + skill filters on BM25)
        List<SearchHit> bm25Hits = keywordIndexPort.search(query, FETCH_TOP_N, minYears, requiredSkills);
        List<SearchHit> vectorHits = resumeVectorPort.semanticSearch(query, FETCH_TOP_N, minYears);

        // Clean empty return when hard filters yield zero hits (RET-04)
        if ((bm25Hits == null || bm25Hits.isEmpty()) && (vectorHits == null || vectorHits.isEmpty())) {
            return List.of();
        }

        // 2. Compute RRF scores per chunkId (1-based rank: first result is rank = 1, NOT 0)
        Map<String, Double> chunkRrfScores = new HashMap<>();
        Map<String, SearchHit> chunkLookup = new HashMap<>();

        accumulateRrf(bm25Hits, chunkRrfScores, chunkLookup);
        accumulateRrf(vectorHits, chunkRrfScores, chunkLookup);

        // 3. Aggregate / deduplicate by candidateId
        Map<String, CandidateAccumulator> byCandidate = new HashMap<>();

        for (Map.Entry<String, Double> entry : chunkRrfScores.entrySet()) {
            String chunkId = entry.getKey();
            double rrfScore = entry.getValue();
            SearchHit hit = chunkLookup.get(chunkId);

            byCandidate.computeIfAbsent(hit.candidateId(), id -> new CandidateAccumulator())
                    .addChunk(hit, rrfScore);
        }

        // 4. Deterministic sort: rrfScore DESC, then candidateId ASC, then slice to topK
        return byCandidate.entrySet().stream()
                .map(entry -> entry.getValue().toCandidateMatch(entry.getKey()))
                .sorted(Comparator
                        .comparingDouble(CandidateMatch::rrfScore).reversed()
                        .thenComparing(CandidateMatch::candidateId))
                .limit(topK)
                .toList();
    }

    private void accumulateRrf(
            List<SearchHit> hits,
            Map<String, Double> chunkRrfScores,
            Map<String, SearchHit> chunkLookup
    ) {
        if (hits == null) {
            return;
        }
        for (int i = 0; i < hits.size(); i++) {
            SearchHit hit = hits.get(i);
            int rank = i + 1; // 1-based rank!
            double contribution = 1.0 / (RRF_K + rank);

            chunkRrfScores.merge(hit.chunkId(), contribution, Double::sum);
            chunkLookup.putIfAbsent(hit.chunkId(), hit);
        }
    }

    private static class CandidateAccumulator {
        private double bestRrfScore = 0.0;
        private final List<ScoredChunk> chunks = new ArrayList<>();

        void addChunk(SearchHit hit, double rrfScore) {
            if (rrfScore > bestRrfScore) {
                bestRrfScore = rrfScore;
            }
            chunks.add(new ScoredChunk(hit, rrfScore));
        }

        CandidateMatch toCandidateMatch(String candidateId) {
            List<SearchHit> topChunks = chunks.stream()
                    .sorted(Comparator
                            .comparingDouble(ScoredChunk::rrfScore).reversed()
                            .thenComparing(sc -> sc.hit().chunkId()))
                    .limit(MAX_CHUNKS_PER_CANDIDATE)
                    .map(ScoredChunk::hit)
                    .toList();

            return new CandidateMatch(candidateId, bestRrfScore, topChunks);
        }
    }

    private record ScoredChunk(SearchHit hit, double rrfScore) {}
}
