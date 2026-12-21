package com.airtribe.recruiter.entities;

import java.util.List;

public record RankSnapshot(
    int iterationNumber,
    String criteriaSummary,
    List<RankedCandidate> orderedCandidates
) {
    public RankSnapshot {
        orderedCandidates = orderedCandidates == null ? List.of() : List.copyOf(orderedCandidates);
    }
}
