package com.airtribe.recruiter.entities;

import java.util.List;

public record CandidateEvaluation(
    String candidateId,
    String resumeId,
    String candidateName,
    double yearsOfExperience,
    double mustHaveMatchRatio,
    double niceToHaveMatchRatio,
    double weightedScore,
    Round roundReached,
    Recommendation recommendation,
    List<String> strengths,
    List<String> gaps,
    List<String> improvementSuggestions,
    List<EvidenceCitation> citations
) {
    public CandidateEvaluation {
        strengths = strengths == null ? List.of() : List.copyOf(strengths);
        gaps = gaps == null ? List.of() : List.copyOf(gaps);
        improvementSuggestions = improvementSuggestions == null ? List.of() : List.copyOf(improvementSuggestions);
        citations = citations == null ? List.of() : List.copyOf(citations);
    }
}
