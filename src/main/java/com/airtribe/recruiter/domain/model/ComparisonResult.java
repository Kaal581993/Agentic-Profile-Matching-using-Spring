package com.airtribe.recruiter.domain.model;

import com.airtribe.recruiter.entities.EvidenceCitation;

import java.util.List;

public record ComparisonResult(
        boolean success,
        String message,
        List<CandidateSnapshot> candidates,
        List<PairwiseDiff> pairwiseDiffs
) {
    public static ComparisonResult error(String message) {
        return new ComparisonResult(false, message, List.of(), List.of());
    }

    public record CandidateSnapshot(
            String candidateId,
            double mustHaveMatchRatio,
            double niceToHaveMatchRatio,
            double yearsOfExperience,
            double weightedScore,
            List<EvidenceCitation> verifiedCitations
    ) {}

    public record PairwiseDiff(
            String candidateA,
            String candidateB,
            double mustHaveDiff,       // A - B
            double niceToHaveDiff,     // A - B
            double experienceDiff,     // A - B
            double weightedScoreDiff   // A - B
    ) {}
}
