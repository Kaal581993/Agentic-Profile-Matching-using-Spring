package com.airtribe.recruiter.agent.verification;

import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.RankSnapshot;
import com.airtribe.recruiter.entities.RankedCandidate;
import com.airtribe.recruiter.entities.Recommendation;
import com.airtribe.recruiter.entities.Round;
import com.airtribe.recruiter.entities.ScoringWeights;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RankDeltaExplainerServiceTest {

    private final RankDeltaExplainerService explainer = new RankDeltaExplainerService();

    @Test
    void explainsSnapshotMovementsAcrossIterations() {
        RankSnapshot prev = new RankSnapshot(1, "React, 3+ yrs", List.of(
                new RankedCandidate("john", 1, 0.85, 1.0, 0.5, 0.8),
                new RankedCandidate("sarah", 2, 0.78, 0.8, 0.6, 0.9),
                new RankedCandidate("bob", 3, 0.60, 0.6, 0.4, 0.6)
        ));
        RankSnapshot curr = new RankSnapshot(2, "React + TS, 3+ yrs", List.of(
                new RankedCandidate("sarah", 1, 0.89, 1.0, 0.6, 0.9),
                new RankedCandidate("john", 2, 0.76, 0.8, 0.5, 0.8),
                new RankedCandidate("alice", 3, 0.72, 0.8, 0.5, 0.7)
        ));

        String diff = explainer.explainSnapshotDiff(prev, curr);

        assertThat(diff)
                .contains("sarah: #2 -> #1 (UP +1)")
                .contains("john: #1 -> #2 (DOWN -1)")
                .contains("alice: NEW at #3")
                .contains("bob: DROPPED OUT from #3");
    }

    @Test
    void explainsPairwiseDifferenceDeterministically() {
        ScoringWeights weights = new ScoringWeights(0.60, 0.25, 0.15);
        CandidateEvaluation john = new CandidateEvaluation(
                "john", "rj", "John", 4.0, 1.0, 0.5, 0.845,
                Round.ROUND_3, Recommendation.HIRE, List.of(), List.of(), List.of(), List.of()
        );
        CandidateEvaluation jane = new CandidateEvaluation(
                "jane", "rn", "Jane", 5.0, 0.75, 1.0, 0.835,
                Round.ROUND_3, Recommendation.HIRE, List.of(), List.of(), List.of(), List.of()
        );

        String explanation = explainer.explainPairwise(john, jane, weights, 5.0);

        assertThat(explanation)
                .contains("John (0.845) ranked ahead of Jane (0.835)")
                .contains("Must-have contribution: +0.150")
                .contains("Nice-to-have contribution: -0.125")
                .contains("Net weighted margin: +0.010");
    }
}
