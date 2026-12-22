package com.airtribe.recruiter.agent.tools;

import com.airtribe.recruiter.domain.model.CandidateMatch;
import com.airtribe.recruiter.infrastructure.parser.MetaDataExtractor;
import com.airtribe.recruiter.infrastructure.retrieval.HybridSearchService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class RagSearchTools {

    private static final int DEFAULT_TOP_K = 10;
    private static final int MIN_TOP_K = 1;
    private static final int MAX_TOP_K = 20;

    private final HybridSearchService hybridSearchService;
    private final MetaDataExtractor metaDataExtractor;

    public RagSearchTools(
            HybridSearchService hybridSearchService,
            MetaDataExtractor metaDataExtractor
    ) {
        this.hybridSearchService = hybridSearchService;
        this.metaDataExtractor = metaDataExtractor;
    }

    /**
     * Hybrid BM25 + semantic vector search over indexed resumes with RRF ranking.
     */
    @Tool(description = "Search indexed resumes using hybrid keyword (BM25) and semantic vector search. "
            + "Returns ranked CandidateMatch records with candidateId, rrfScore, and top matching chunks "
            + "(including chunkId for exact citations).")
    public List<CandidateMatch> searchResumes(
            @ToolParam(description = "Free-text search query describing the role, responsibilities, or technologies.")
            String query,

            @ToolParam(description = "Minimum years of experience required (e.g., 3.0). Use 0 if unspecified.")
            Double minYears,

            @ToolParam(description = "List of required skills to filter by (e.g., ['Java', 'React.js', 'C++']). May be empty.")
            List<String> requiredSkills,

            @ToolParam(description = "Maximum number of candidates to return (1 to 20, defaults to 10).")
            Integer topK
    ) {
        // 1. Safe defaults for nullable LLM parameters
        double safeMinYears = (minYears == null || minYears < 0.0) ? 0.0 : minYears;
        int safeTopK = (topK == null) ? DEFAULT_TOP_K : Math.max(MIN_TOP_K, Math.min(MAX_TOP_K, topK));

        // 2. Normalize every required skill through MetaDataExtractor (matches index-time normalization)
        List<String> normalizedSkills = (requiredSkills == null)
                ? List.of()
                : requiredSkills.stream()
                        .map(metaDataExtractor::normalizeSkill)
                        .filter(skill -> !skill.isBlank())
                        .distinct()
                        .toList();

        // 3. Delegate straight to HybridSearchService (RRF fusion + deduplication)
        return hybridSearchService.search(query, safeMinYears, normalizedSkills, safeTopK);
    }
}
