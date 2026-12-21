package com.airtribe.recruiter.state;

import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.JobRequirements;
import com.airtribe.recruiter.entities.MatchReport;
import com.airtribe.recruiter.entities.RankSnapshot;
import com.airtribe.recruiter.entities.RankedCandidate;
import com.airtribe.recruiter.entities.Recommendation;
import com.airtribe.recruiter.entities.Round;
import com.airtribe.recruiter.entities.ScoringWeights;
import org.bsc.langgraph4j.state.AgentState;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MatchingAgentStateTest {

    @Test
    void emptyStateReturnsSafeDefaults() {
        MatchingAgentState state = new MatchingAgentState(Map.of());

        assertThat(state.sessionId()).isEmpty();
        assertThat(state.rawJd()).isEmpty();
        assertThat(state.jobRequirements()).isEmpty();
        assertThat(state.previousRankSnapshot()).isEmpty();
        assertThat(state.currentRankSnapshot()).isEmpty();
        assertThat(state.matchReport()).isEmpty();
        assertThat(state.pendingUserAction()).isEmpty();
        assertThat(state.conversationHistory()).isEmpty();
        assertThat(state.candidatePoolIds()).isEmpty();
        assertThat(state.evaluations()).isEmpty();
        assertThat(state.iterationCount()).isZero();
    }

    @Test
    void conversationHistoryAppendsAndPreservesDuplicates() {
        Map<String, Object> data = Map.of();

        data = AgentState.updateState(
            data,
            Map.of(MatchingAgentState.CONVERSATION_HISTORY, "Find React engineers"),
            MatchingAgentState.SCHEMA
        );
        data = AgentState.updateState(
            data,
            Map.of(MatchingAgentState.CONVERSATION_HISTORY, "continue"),
            MatchingAgentState.SCHEMA
        );
        data = AgentState.updateState(
            data,
            Map.of(MatchingAgentState.CONVERSATION_HISTORY, "continue"),
            MatchingAgentState.SCHEMA
        );

        MatchingAgentState state = new MatchingAgentState(data);
        assertThat(state.conversationHistory())
            .containsExactly("Find React engineers", "continue", "continue");
    }

    @Test
    void overwriteChannelsReplacePreviousValuesAndTypedGettersWork() {
        JobRequirements initialReqs = new JobRequirements(
            "React Dev", List.of("React"), List.of(), 3.0, null, List.of(), ScoringWeights.defaults()
        );
        JobRequirements refinedReqs = new JobRequirements(
            "React Dev", List.of("React", "TypeScript"), List.of(), 4.0, null, List.of(), ScoringWeights.defaults()
        );
        RankSnapshot snap1 = new RankSnapshot(1, "v1", List.of(new RankedCandidate("c1", 1, 0.8, 1.0, 0.0, 0.8)));
        RankSnapshot snap2 = new RankSnapshot(2, "v2", List.of(new RankedCandidate("c2", 1, 0.9, 1.0, 0.5, 0.9)));
        CandidateEvaluation eval = new CandidateEvaluation(
            "c2", "r2", "John", 4.5, 1.0, 0.5, 0.9,
            Round.ROUND_3, Recommendation.HIRE, List.of("TS"), List.of(), List.of(), List.of()
        );
        MatchReport report = new MatchReport(
            "sess-1", "refined", 100, List.of("c2"), List.of(eval), "c2 moved to #1", Instant.now()
        );

        Map<String, Object> data = AgentState.updateState(
            Map.of(),
            Map.of(
                MatchingAgentState.SESSION_ID, "sess-1",
                MatchingAgentState.JOB_REQUIREMENTS, initialReqs,
                MatchingAgentState.CURRENT_RANK_SNAPSHOT, snap1,
                MatchingAgentState.ITERATION_COUNT, 1
            ),
            MatchingAgentState.SCHEMA
        );

        data = AgentState.updateState(
            data,
            Map.of(
                MatchingAgentState.JOB_REQUIREMENTS, refinedReqs,
                MatchingAgentState.PREVIOUS_RANK_SNAPSHOT, snap1,
                MatchingAgentState.CURRENT_RANK_SNAPSHOT, snap2,
                MatchingAgentState.CANDIDATE_POOL_IDS, List.of("c2", "c1"),
                MatchingAgentState.EVALUATIONS, List.of(eval),
                MatchingAgentState.MATCH_REPORT, report,
                MatchingAgentState.PENDING_USER_ACTION, "REVIEW_REPORT",
                MatchingAgentState.ITERATION_COUNT, 2
            ),
            MatchingAgentState.SCHEMA
        );

        MatchingAgentState state = new MatchingAgentState(data);
        assertThat(state.sessionId()).contains("sess-1");
        assertThat(state.jobRequirements()).contains(refinedReqs);
        assertThat(state.previousRankSnapshot()).contains(snap1);
        assertThat(state.currentRankSnapshot()).contains(snap2);
        assertThat(state.candidatePoolIds()).containsExactly("c2", "c1");
        assertThat(state.evaluations()).containsExactly(eval);
        assertThat(state.matchReport()).contains(report);
        assertThat(state.pendingUserAction()).contains("REVIEW_REPORT");
        assertThat(state.iterationCount()).isEqualTo(2);
    }
}
