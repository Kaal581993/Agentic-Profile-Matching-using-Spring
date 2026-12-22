package com.airtribe.recruiter.entities;

import java.io.Serializable;
import java.util.List;

public record JobRequirements(
    String roleTitle,
    List<String> mustHaveSkills,
    List<String> niceToHaveSkills,
    double minExperience,
    Double maxExperience,
    List<String> domainConstraints,
    ScoringWeights scoringWeights
) implements Serializable {
    public JobRequirements {
        mustHaveSkills = mustHaveSkills == null ? List.of() : List.copyOf(mustHaveSkills);
        niceToHaveSkills = niceToHaveSkills == null ? List.of() : List.copyOf(niceToHaveSkills);
        domainConstraints = domainConstraints == null ? List.of() : List.copyOf(domainConstraints);
        scoringWeights = scoringWeights == null ? ScoringWeights.defaults() : scoringWeights;
        if (minExperience < 0) {
            throw new IllegalArgumentException("minExperience cannot be negative");
        }
        if (maxExperience != null && maxExperience < minExperience) {
            throw new IllegalArgumentException("maxExperience cannot be less than minExperience");
        }
    }
}
