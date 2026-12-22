package com.airtribe.recruiter.domain.port;

import com.airtribe.recruiter.domain.model.ResumeChunk;
import com.airtribe.recruiter.domain.model.SearchHit;

import java.util.List;

public interface KeywordIndexPort {
    void indexChunk(ResumeChunk chunk);

    default List<SearchHit> search(String query, int topK) {
        return search(query, topK, 0.0, List.of());
    }

    List<SearchHit> search(String query, int topK, double minYears, List<String> requiredSkills);

    void removeCandidate(String candidateId);
}
