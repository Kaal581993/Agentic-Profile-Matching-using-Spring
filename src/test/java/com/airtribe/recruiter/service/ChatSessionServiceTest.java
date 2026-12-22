package com.airtribe.recruiter.service;

import com.airtribe.recruiter.agent.tools.RecruitmentTools;
import com.airtribe.recruiter.agent.verification.RankDeltaExplainerService;
import com.airtribe.recruiter.api.dto.ChatDtos.ChatTurnResponse;
import com.airtribe.recruiter.domain.model.ComparisonResult;
import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.JobRequirements;
import com.airtribe.recruiter.entities.MatchReport;
import com.airtribe.recruiter.entities.RankSnapshot;
import com.airtribe.recruiter.entities.RankedCandidate;
import com.airtribe.recruiter.entities.Recommendation;
import com.airtribe.recruiter.entities.Round;
import com.airtribe.recruiter.entities.ScoringWeights;
import com.airtribe.recruiter.infrastructure.persistence.PostgresCheckpointStore;
import com.airtribe.recruiter.service.IntentRouterService.UserIntent;
import com.airtribe.recruiter.state.MatchingAgentState;
import org.bsc.langgraph4j.CompiledGraph;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatSessionServiceTest {

    @SuppressWarnings({"unchecked", "deprecation"})
    @Test
    void analyticalQueriesShortCircuitGraphExecution() {
        CompiledGraph<MatchingAgentState> graph = mock(CompiledGraph.class);
        PostgresCheckpointStore store = mock(PostgresCheckpointStore.class);
        RecruitmentTools tools = mock(RecruitmentTools.class);

        CandidateEvaluation john = new CandidateEvaluation(
                "john", "rj", "John", 4.0, 1.0, 0.5, 0.845,
                Round.ROUND_3, Recommendation.HIRE, List.of(), List.of(), List.of(), List.of()
        );
        CandidateEvaluation jane = new CandidateEvaluation(
                "jane", "rn", "Jane", 5.0, 0.75, 1.0, 0.835,
                Round.ROUND_3, Recommendation.BORDERLINE, List.of(), List.of(), List.of("TS proof"), List.of()
        );
        MatchingAgentState savedState = new MatchingAgentState(Map.of(
                MatchingAgentState.SESSION_ID, "s1",
                MatchingAgentState.EVALUATIONS, List.of(john, jane),
                MatchingAgentState.JOB_REQUIREMENTS, new JobRequirements(
                        "React Dev", List.of("React"), List.of(), 3.0, null, List.of(), ScoringWeights.defaults()
                ),
                MatchingAgentState.ITERATION_COUNT, 1
        ));

        when(store.loadLatestCheckpoint("s1")).thenReturn(Optional.of(savedState));
        when(tools.compareCandidates(List.of("john", "jane")))
                .thenReturn(new ComparisonResult(true, "Comparison complete.", List.of(), List.of()));
        when(tools.generateInterviewQuestions("jane")).thenReturn(List.of("Q1", "Q2"));

        ChatSessionService service = new ChatSessionService(
                graph, store, new IntentRouterService(), tools, new RankDeltaExplainerService()
        );

        ChatTurnResponse compare = service.handleMessage("s1", "Compare top 3 side by side", List.of());
        assertThat(compare.intent()).isEqualTo(UserIntent.COMPARE_CANDIDATES);
        assertThat(compare.comparison().success()).isTrue();

        ChatTurnResponse explain = service.handleMessage("s1", "Why did John rank higher than Jane?", List.of());
        assertThat(explain.intent()).isEqualTo(UserIntent.EXPLAIN_RANKING);
        assertThat(explain.reply()).contains("John (0.845) ranked ahead of Jane (0.835)");

        ChatTurnResponse questions = service.handleMessage("s1", "Generate interview questions for borderline candidate", List.of());
        assertThat(questions.intent()).isEqualTo(UserIntent.GENERATE_QUESTIONS);
        assertThat(questions.interviewQuestions()).containsExactly("Q1", "Q2");

        // None of the analytical follow-ups should re-run the full 100-resume graph (AGT-04)!
        verify(graph, never()).invoke(anyMap());
    }

    @SuppressWarnings({"unchecked", "deprecation"})
    @Test
    void refinementReInvokesGraphAndSavesNewCheckpoint() {
        CompiledGraph<MatchingAgentState> graph = mock(CompiledGraph.class);
        PostgresCheckpointStore store = mock(PostgresCheckpointStore.class);

        MatchingAgentState initial = new MatchingAgentState(Map.of(
                MatchingAgentState.SESSION_ID, "s2",
                MatchingAgentState.RAW_JD, "React engineer 3+ yrs",
                MatchingAgentState.ITERATION_COUNT, 1,
                MatchingAgentState.CURRENT_RANK_SNAPSHOT,
                new RankSnapshot(1, "v1", List.of(new RankedCandidate("john", 1, 0.85, 1.0, 0.5, 1.0)))
        ));
        MatchReport refinedReport = new MatchReport(
                "s2", "React + TS", 100, List.of("sarah"), List.of(), "sarah moved UP +1", Instant.now()
        );
        MatchingAgentState afterRefine = new MatchingAgentState(Map.of(
                MatchingAgentState.SESSION_ID, "s2",
                MatchingAgentState.MATCH_REPORT, refinedReport,
                MatchingAgentState.ITERATION_COUNT, 2
        ));

        when(store.loadLatestCheckpoint("s2")).thenReturn(Optional.of(initial));
        when(graph.invoke(anyMap())).thenReturn(Optional.of(afterRefine));

        ChatSessionService service = new ChatSessionService(
                graph, store, new IntentRouterService(), mock(RecruitmentTools.class), new RankDeltaExplainerService()
        );

        ChatTurnResponse response = service.handleMessage("s2", "Actually, also require TypeScript", List.of());

        assertThat(response.intent()).isEqualTo(UserIntent.REFINE_REQUIREMENTS);
        assertThat(response.reply()).contains("sarah moved UP +1");
        assertThat(response.iterationCount()).isEqualTo(2);
        verify(store).saveCheckpoint(anyString(), anyString(), anyInt(), any());
    }
}
