package com.airtribe.recruiter.entities;

public record RankedCandidate(
    String candidateId,
    int rank,
    double totalScore,
    double mustHaveRatio,
    double niceToHaveRatio,
    double experienceScore
) {
}
