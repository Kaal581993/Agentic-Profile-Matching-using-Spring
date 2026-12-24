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

    /**
     * Normalizes positive weights to sum to 1.0, or returns {@link #defaults()} if all values are non-positive/invalid.
     * Keeps the canonical constructor strict while safely handling unnormalized LLM outputs.
     */
    public static ScoringWeights normalized(double mustHaveWeight, double niceToHaveWeight, double experienceWeight) {
        double m = (Double.isFinite(mustHaveWeight) && mustHaveWeight > 0) ? mustHaveWeight : 0.0;
        double n = (Double.isFinite(niceToHaveWeight) && niceToHaveWeight > 0) ? niceToHaveWeight : 0.0;
        double e = (Double.isFinite(experienceWeight) && experienceWeight > 0) ? experienceWeight : 0.0;
        double sum = m + n + e;
        if (sum <= 0.0) {
            return defaults();
        }
        double normM = m / sum;
        double normN = n / sum;
        double normE = Math.max(0.0, 1.0 - normM - normN);
        return new ScoringWeights(normM, normN, normE);
    }
}
