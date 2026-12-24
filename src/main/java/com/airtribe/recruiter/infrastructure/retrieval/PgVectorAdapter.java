package com.airtribe.recruiter.infrastructure.retrieval;

import com.airtribe.recruiter.domain.model.ResumeChunk;
import com.airtribe.recruiter.domain.model.SearchHit;
import com.airtribe.recruiter.domain.port.ResumeVectorPort;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class PgVectorAdapter implements ResumeVectorPort {

    private final VectorStore vectorStore;

    public PgVectorAdapter(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    @Override
    public void indexChunks(List<ResumeChunk> chunks) {
        if (chunks == null || chunks.isEmpty()) {
            return;
        }

        List<Document> documents = chunks.stream()
            .map(chunk -> Document.builder()
                // PgVectorStore requires a UUID id column; derive it deterministically from chunkId for idempotent upserts
                .id(UUID.nameUUIDFromBytes(chunk.chunkId().getBytes(StandardCharsets.UTF_8)).toString())
                .text(chunk.text())
                .metadata(Map.of(
                    "candidate_id", chunk.candidateId(),
                    "chunk_id", chunk.chunkId(),
                    "section_name", chunk.sectionName(),
                    "years", chunk.yearsOfExperience()
                ))
                .build())
            .toList();

        vectorStore.add(documents);
    }

    @Override
    public List<SearchHit> semanticSearch(String query, int topK, double minYears) {
        if (query == null || query.isBlank() || topK <= 0) {
            return List.of();
        }

        SearchRequest.Builder requestBuilder = SearchRequest.builder()
            .query(query.trim())
            .topK(topK);

        if (minYears > 0) {
            FilterExpressionBuilder b = new FilterExpressionBuilder();
            requestBuilder.filterExpression(b.gte("years", minYears).build());
        }

        List<Document> matchedDocs = vectorStore.similaritySearch(requestBuilder.build());
        if (matchedDocs == null || matchedDocs.isEmpty()) {
            return List.of();
        }

        return matchedDocs.stream()
            .map(doc -> {
                Map<String, Object> meta = doc.getMetadata();
                String candidateId = String.valueOf(meta.getOrDefault("candidate_id", ""));
                String chunkId = String.valueOf(meta.getOrDefault("chunk_id", doc.getId()));
                double score = doc.getScore() != null ? doc.getScore() : 0.0;
                return new SearchHit(candidateId, chunkId, doc.getText(), score);
            })
            .toList();
    }
}
