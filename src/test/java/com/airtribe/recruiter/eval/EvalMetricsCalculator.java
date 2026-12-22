package com.airtribe.recruiter.eval;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

public final class EvalMetricsCalculator {

    private EvalMetricsCalculator() {
    }

    public static double recallAtK(Collection<String> expectedIds, Collection<String> actualTopKIds) {
        if (expectedIds == null || expectedIds.isEmpty()) {
            return (actualTopKIds == null || actualTopKIds.isEmpty()) ? 1.0 : 0.0;
        }
        Set<String> actualSet = (actualTopKIds == null) ? Set.of() : new HashSet<>(actualTopKIds);
        long hits = expectedIds.stream().filter(actualSet::contains).count();
        return (double) hits / expectedIds.size();
    }

    public static double passRate(int passed, int total) {
        if (total <= 0) {
            return 0.0;
        }
        return (double) passed / total;
    }

    public record EvalSummary(
            int totalCases,
            int passedCases,
            double overallPassRate,
            double avgRecallAt10,
            double groundingPassRate,
            double decisionAccuracy,
            double securityBlockRate
    ) {
    }
}
