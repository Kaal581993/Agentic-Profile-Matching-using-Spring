package com.airtribe.recruiter.entities;

import java.io.Serializable;

public record RankedCandidate(
    String candidateId,
    int rank,
    double totalScore,
    double mustHaveRatio,
    double niceToHaveRatio,
    double experienceScore
) implements Serializable {
}
