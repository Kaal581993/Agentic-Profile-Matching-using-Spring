package com.airtribe.recruiter.agent.tools;

import com.airtribe.recruiter.domain.model.CandidateMatch;
import com.airtribe.recruiter.infrastructure.parser.MetaDataExtractor;
import com.airtribe.recruiter.infrastructure.retrieval.HybridSearchService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RagSearchToolsTest {

    @Test
    void normalizesSkillsAndClampsTopK() {
        HybridSearchService hybridSearch = Mockito.mock(HybridSearchService.class);
        MetaDataExtractor extractor = new MetaDataExtractor();
        RagSearchTools tools = new RagSearchTools(hybridSearch, extractor);

        when(hybridSearch.search("Senior backend", 3.0, List.of("react", "c++"), 20))
                .thenReturn(List.of(new CandidateMatch("cand-1", 0.032, List.of())));

        List<CandidateMatch> results = tools.searchResumes(
                "Senior backend",
                3.0,
                List.of("React.js", "C++", "  "),
                999 // exceeds max -> should clamp to 20
        );

        assertEquals(1, results.size());
        verify(hybridSearch).search("Senior backend", 3.0, List.of("react", "c++"), 20);
    }

    @Test
    void defaultsNullTopKAndMinYears() {
        HybridSearchService hybridSearch = Mockito.mock(HybridSearchService.class);
        RagSearchTools tools = new RagSearchTools(hybridSearch, new MetaDataExtractor());

        tools.searchResumes("Java dev", null, null, null);

        verify(hybridSearch).search("Java dev", 0.0, List.of(), 10);
    }
}
