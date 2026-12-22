package com.airtribe.recruiter.entities;

import java.io.Serializable;

public record ScoringWeights(
    double mustHaveWeight,
    double niceToHaveWeight,
    double experienceWeight
) implements Serializable {
    private static final double TOLERANCE = 1e-6;

    public ScoringWeights {
        if (mustHaveWeight < 0 || niceToHaveWeight < 0 || experienceWeight < 0) {
            throw new IllegalArgumentException("Scoring weights must be non-negative");
        }
        double sum = mustHaveWeight + niceToHaveWeight + experienceWeight;
        if (Math.abs(sum - 1.0) > TOLERANCE) {
            throw new IllegalArgumentException(
                "Scoring weights must sum to 1.0, got: " + sum
            );
        }
    }

    public static ScoringWeights defaults() {
        return new ScoringWeights(0.60, 0.25, 0.15);
    }
}
