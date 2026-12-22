package com.airtribe.recruiter.entities;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

public record MatchReport(
    String sessionId,
    String jdSummary,
    int totalScreened,
    List<String> top10Ids,
    List<CandidateEvaluation> evaluations,
    String rankDeltaExplanation,
    Instant generatedAt
) implements Serializable {
    public MatchReport {
        top10Ids = top10Ids == null ? List.of() : List.copyOf(top10Ids);
        evaluations = evaluations == null ? List.of() : List.copyOf(evaluations);
    }
}
