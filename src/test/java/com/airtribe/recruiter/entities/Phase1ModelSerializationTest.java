package com.airtribe.recruiter.entities;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Phase1ModelSerializationTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void matchReportRoundTripsThroughJackson3() {
        EvidenceCitation citation = new EvidenceCitation(
            "res-1",
            "chunk-2",
            "Experience",
            "cand-1",
            "Built React dashboards for 4 years",
            true
        );

        CandidateEvaluation evaluation = new CandidateEvaluation(
            "cand-1",
            "res-1",
            "Alice Johnson",
            4.2,
            1.0,
            0.5,
            0.84,
            Round.ROUND_3,
            Recommendation.HIRE,
            List.of("Strong React experience"),
            List.of("No GraphQL mentioned"),
            List.of("Highlight any API schema work"),
            List.of(citation)
        );

        MatchReport original = new MatchReport(
            "session-123",
            "Senior React Engineer (3+ yrs)",
            120,
            List.of("cand-1", "cand-2"),
            List.of(evaluation),
            "No prior snapshot",
            Instant.parse("2026-12-21T12:00:00Z")
        );

        String json = jsonMapper.writeValueAsString(original);
        MatchReport restored = jsonMapper.readValue(json, MatchReport.class);

        assertThat(restored).isEqualTo(original);
    }

    @Test
    void jobRequirementsRoundTripsThroughJackson3() {
        JobRequirements original = new JobRequirements(
            "Senior Frontend Engineer",
            List.of("React", "TypeScript"),
            List.of("GraphQL", "Next.js"),
            3.0,
            8.0,
            List.of("B2B SaaS"),
            ScoringWeights.defaults()
        );

        String json = jsonMapper.writeValueAsString(original);
        JobRequirements restored = jsonMapper.readValue(json, JobRequirements.class);

        assertThat(restored).isEqualTo(original);
    }

    @Test
    void rankSnapshotPreservesCandidateOrderAcrossRoundTrip() {
        RankSnapshot original = new RankSnapshot(
            2,
            "React + TypeScript, 3+ yrs",
            List.of(
                new RankedCandidate("john", 1, 0.845, 1.0, 0.5, 0.8),
                new RankedCandidate("jane", 2, 0.835, 0.75, 1.0, 0.9)
            )
        );

        String json = jsonMapper.writeValueAsString(original);
        RankSnapshot restored = jsonMapper.readValue(json, RankSnapshot.class);

        assertThat(restored).isEqualTo(original);
        assertThat(restored.orderedCandidates())
            .extracting(RankedCandidate::candidateId)
            .containsExactly("john", "jane");
    }

    @Test
    void scoringWeightsEnforcesNonNegativeAndUnitSum() {
        assertThat(ScoringWeights.defaults().mustHaveWeight()
            + ScoringWeights.defaults().niceToHaveWeight()
            + ScoringWeights.defaults().experienceWeight())
            .isEqualTo(1.0);

        assertThatThrownBy(() -> new ScoringWeights(0.5, 0.5, 0.5))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("sum to 1.0");

        assertThatThrownBy(() -> new ScoringWeights(-0.1, 0.6, 0.5))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("non-negative");
    }

    @Test
    void scoringWeightsNormalizedHandlesUnnormalizedAndInvalidSums() {
        ScoringWeights equal = ScoringWeights.normalized(1.0, 1.0, 1.0);
        assertThat(equal.mustHaveWeight() + equal.niceToHaveWeight() + equal.experienceWeight())
            .isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(equal.mustHaveWeight()).isCloseTo(1.0 / 3.0, org.assertj.core.data.Offset.offset(1e-6));

        assertThat(ScoringWeights.normalized(0.0, 0.0, 0.0)).isEqualTo(ScoringWeights.defaults());
        assertThat(ScoringWeights.normalized(-1.0, Double.NaN, 0.0)).isEqualTo(ScoringWeights.defaults());
        assertThat(ScoringWeights.normalized(2.0, 2.0, 0.0)).isEqualTo(new ScoringWeights(0.5, 0.5, 0.0));
    }

    @Test
    void jobRequirementsRejectsInvalidExperienceRangesAndDefaultsNullLists() {
        assertThatThrownBy(() -> new JobRequirements(
            "Engineer", List.of("Java"), null, 5.0, 2.0, null, null
        ))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("maxExperience");

        assertThatThrownBy(() -> new JobRequirements(
            "Engineer", List.of("Java"), null, -1.0, null, null, null
        ))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("negative");

        JobRequirements sanitized = new JobRequirements(
            "Engineer", null, null, 3.0, null, null, null
        );
        assertThat(sanitized.mustHaveSkills()).isEmpty();
        assertThat(sanitized.niceToHaveSkills()).isEmpty();
        assertThat(sanitized.domainConstraints()).isEmpty();
        assertThat(sanitized.scoringWeights()).isEqualTo(ScoringWeights.defaults());
    }

    @Test
    void domainRecordsDefaultNullCollectionsToEmptyLists() {
        CandidateEvaluation eval = new CandidateEvaluation(
            "c1", "r1", "Jane", 2.9, 0.5, 0.0, 0.4,
            Round.ROUND_2, Recommendation.BORDERLINE,
            null, null, null, null
        );
        assertThat(eval.strengths()).isEmpty();
        assertThat(eval.gaps()).isEmpty();
        assertThat(eval.improvementSuggestions()).isEmpty();
        assertThat(eval.citations()).isEmpty();

        RankSnapshot snapshot = new RankSnapshot(1, "criteria", null);
        assertThat(snapshot.orderedCandidates()).isEmpty();

        MatchReport report = new MatchReport("s1", "jd", 0, null, null, null, Instant.EPOCH);
        assertThat(report.top10Ids()).isEmpty();
        assertThat(report.evaluations()).isEmpty();
    }
}
