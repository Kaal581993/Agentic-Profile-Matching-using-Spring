package com.airtribe.recruiter.agent.verification;

import com.airtribe.recruiter.entities.CandidateEvaluation;

import java.util.List;

public record VerificationResult(
        CandidateEvaluation verifiedEvaluation,
        boolean allCitationsVerified,
        boolean scoreMathValid,
        List<String> issues
) {
    public VerificationResult {
        issues = (issues == null) ? List.of() : List.copyOf(issues);
    }
}
