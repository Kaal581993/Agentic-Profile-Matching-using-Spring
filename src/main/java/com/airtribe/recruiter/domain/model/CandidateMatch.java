package com.airtribe.recruiter.domain.model;

import java.util.List;

public record CandidateMatch(
        String candidateId,
        double rrfScore,
        List<SearchHit> topChunks
) {
    public CandidateMatch {
        topChunks = (topChunks == null) ? List.of() : List.copyOf(topChunks);
    }
}
