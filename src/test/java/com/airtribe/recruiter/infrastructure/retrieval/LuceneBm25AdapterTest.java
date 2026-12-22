package com.airtribe.recruiter.infrastructure.retrieval;

import com.airtribe.recruiter.domain.model.ResumeChunk;
import com.airtribe.recruiter.domain.model.SearchHit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LuceneBm25AdapterTest {

    private final LuceneBm25Adapter adapter = new LuceneBm25Adapter(1.2f, 0.75f);

    @Test
    void indexesMultiValuedSkillsAsSeparateTerms() {
        // Review Gap #1 regression test: "java,spring boot,react" must match "react" independently
        adapter.indexChunk(new ResumeChunk(
            "cand-1", "cand-1::0", "Skills",
            "Experienced fullstack developer building modern web apps",
            4.0,
            List.of("java", "spring boot", "react")
        ));

        List<SearchHit> reactHits = adapter.search("web apps", 10, 0.0, List.of("react"));
        List<SearchHit> springBootHits = adapter.search("", 10, 0.0, List.of("spring boot"));
        List<SearchHit> missHits = adapter.search("", 10, 0.0, List.of("kubernetes"));

        assertThat(reactHits).extracting(SearchHit::candidateId).containsExactly("cand-1");
        assertThat(springBootHits).extracting(SearchHit::candidateId).containsExactly("cand-1");
        assertThat(missHits).isEmpty();
    }

    @Test
    void enforcesExactDoubleYearsBoundary() {
        // RET-03: 2.9 excluded when minYears = 3.0, while 3.0 and 3.1 are included
        adapter.indexChunk(new ResumeChunk(
            "cand-29", "cand-29::0", "Experience", "React developer", 2.9, List.of("react")
        ));
        adapter.indexChunk(new ResumeChunk(
            "cand-30", "cand-30::0", "Experience", "React developer", 3.0, List.of("react")
        ));
        adapter.indexChunk(new ResumeChunk(
            "cand-31", "cand-31::0", "Experience", "React developer", 3.1, List.of("react")
        ));

        List<SearchHit> hits = adapter.search("React", 10, 3.0, List.of("react"));

        assertThat(hits)
            .extracting(SearchHit::candidateId)
            .containsExactlyInAnyOrder("cand-30", "cand-31")
            .doesNotContain("cand-29");
    }

    @Test
    void handlesSpecialSymbolsAndZeroMatchesCleanly() {
        adapter.indexChunk(new ResumeChunk(
            "cand-cpp", "cand-cpp::0", "Skills", "Low latency C++ systems engineer", 6.0, List.of("c++")
        ));

        List<SearchHit> cppHits = adapter.search("C++", 10, 0.0, List.of("c++"));
        List<SearchHit> emptyHits = adapter.search("COBOL Quantum", 10, 20.0, List.of("cobol"));

        assertThat(cppHits).extracting(SearchHit::candidateId).containsExactly("cand-cpp");
        assertThat(emptyHits).isEmpty();
    }

    @Test
    void removesCandidateFromIndex() {
        adapter.indexChunk(new ResumeChunk(
            "cand-del", "cand-del::0", "Skills", "Kafka streaming engineer", 5.0, List.of("kafka")
        ));
        assertThat(adapter.search("Kafka", 10)).hasSize(1);

        adapter.removeCandidate("cand-del");
        assertThat(adapter.search("Kafka", 10)).isEmpty();
    }
}
