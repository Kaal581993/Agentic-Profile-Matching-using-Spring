package com.airtribe.recruiter.service.strategy;

import com.airtribe.recruiter.domain.model.CandidateMatch;
import com.airtribe.recruiter.entities.JobRequirements;
import com.airtribe.recruiter.infrastructure.parser.MetaDataExtractor;
import com.airtribe.recruiter.infrastructure.retrieval.HybridSearchService;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class InitialScreenStage implements ScreeningRoundStrategy<JobRequirements, List<CandidateMatch>> {

    private static final int ROUND_1_TOP_K = 10;

    private final HybridSearchService hybridSearchService;
    private final MetaDataExtractor metaDataExtractor;

    public InitialScreenStage(
            HybridSearchService hybridSearchService,
            MetaDataExtractor metaDataExtractor
    ) {
        this.hybridSearchService = hybridSearchService;
        this.metaDataExtractor = metaDataExtractor;
    }

    @Override
    public String roundName() {
        return "round_1_initial_screen";
    }

    @Override
    public List<CandidateMatch> execute(JobRequirements reqs) {
        if (reqs == null) {
            return List.of();
        }

        List<String> normalizedMustHaves = (reqs.mustHaveSkills() == null)
                ? List.of()
                : reqs.mustHaveSkills().stream()
                        .map(metaDataExtractor::normalizeSkill)
                        .filter(s -> !s.isBlank())
                        .distinct()
                        .toList();

        String query = (reqs.roleTitle() == null ? "" : reqs.roleTitle())
                + " " + String.join(" ", normalizedMustHaves);

        return hybridSearchService.search(
                query.trim(),
                reqs.minExperience(),
                normalizedMustHaves,
                ROUND_1_TOP_K
        );
    }
}
