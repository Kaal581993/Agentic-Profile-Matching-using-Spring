package com.airtribe.recruiter.entities;

import java.io.Serializable;
import java.util.List;

public record RankSnapshot(
    int iterationNumber,
    String criteriaSummary,
    List<RankedCandidate> orderedCandidates
) implements Serializable {
    public RankSnapshot {
        orderedCandidates = orderedCandidates == null ? List.of() : List.copyOf(orderedCandidates);
    }
}
