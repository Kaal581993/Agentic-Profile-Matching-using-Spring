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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatSessionServiceTest {

    @Mock
    private CompiledGraph<MatchingAgentState> matchingAgentGraph;

    @Mock
    private PostgresCheckpointStore checkpointStore;

    @Mock
    private RecruitmentTools recruitmentTools;

    private ChatSessionService service;
    private CandidateEvaluation john;
    private CandidateEvaluation jane;
    private JobRequirements defaultReqs;

    @BeforeEach
    void setUp() {
        service = new ChatSessionService(
                matchingAgentGraph,
                checkpointStore,
                new IntentRouterService(),
                recruitmentTools,
                new RankDeltaExplainerService()
        );
        john = new CandidateEvaluation(
                "john", "rj", "John", 4.0, 1.0, 0.5, 0.845,
                Round.ROUND_3, Recommendation.HIRE, List.of(), List.of(), List.of(), List.of()
        );
        jane = new CandidateEvaluation(
                "jane", "rn", "Jane", 5.0, 0.75, 1.0, 0.835,
                Round.ROUND_3, Recommendation.BORDERLINE, List.of(), List.of(), List.of("TS proof"), List.of()
        );
        defaultReqs = new JobRequirements(
                "React Dev", List.of("React"), List.of(), 3.0, null, List.of(), ScoringWeights.defaults()
        );
    }

    // ---- startSession ----

    @SuppressWarnings("deprecation")
    @Test
    void startSession_happyPathWithReport_savesCheckpointAndReturnsSummary() {
        // Arrange
        MatchReport report = new MatchReport(
                "sess-1", "React Dev", 120, List.of("john", "jane"), List.of(john, jane), "init", Instant.now()
        );
        MatchingAgentState finalState = new MatchingAgentState(Map.of(
                MatchingAgentState.MATCH_REPORT, report,
                MatchingAgentState.ITERATION_COUNT, 1
        ));
        when(matchingAgentGraph.invoke(anyMap())).thenReturn(Optional.of(finalState));

        // Act
        ChatTurnResponse response = service.startSession("  Senior React Developer 3+ years  ");

        // Assert
        assertThat(response.sessionId()).isNotBlank();
        assertThat(response.intent()).isEqualTo(UserIntent.NEW_JD_SEARCH);
        assertThat(response.reply()).isEqualTo("Screening complete: evaluated 2 candidates out of 120.");
        assertThat(response.report()).isEqualTo(report);
        assertThat(response.iterationCount()).isEqualTo(1);
        verify(checkpointStore).saveCheckpoint(eq(response.sessionId()), eq("session_start"), eq(1), anyMap());
    }

    @SuppressWarnings("deprecation")
    @Test
    void startSession_whenGraphProducesNoReport_returnsClarificationReply() {
        // Arrange
        MatchingAgentState finalState = new MatchingAgentState(Map.of(
                MatchingAgentState.ITERATION_COUNT, 0
        ));
        when(matchingAgentGraph.invoke(anyMap())).thenReturn(Optional.of(finalState));

        // Act
        ChatTurnResponse response = service.startSession("Need a developer");

        // Assert
        assertThat(response.report()).isNull();
        assertThat(response.reply()).contains("Please provide more details");
        verify(checkpointStore).saveCheckpoint(eq(response.sessionId()), eq("session_start"), eq(0), anyMap());
    }

    @Test
    void startSession_blankOrNullJd_throwsIllegalArgumentException() {
        // Arrange / Act / Assert
        assertThatThrownBy(() -> service.startSession(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Job description");
        assertThatThrownBy(() -> service.startSession("   "))
                .isInstanceOf(IllegalArgumentException.class);
        verify(checkpointStore, never()).saveCheckpoint(anyString(), anyString(), anyInt(), anyMap());
    }

    @SuppressWarnings("deprecation")
    @Test
    void startSession_whenGraphReturnsEmpty_throwsIllegalStateException() {
        // Arrange
        when(matchingAgentGraph.invoke(anyMap())).thenReturn(Optional.empty());

        // Act / Assert
        assertThatThrownBy(() -> service.startSession("Senior Java Engineer 5+ years"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("empty state");
        verify(checkpointStore, never()).saveCheckpoint(anyString(), anyString(), anyInt(), anyMap());
    }

    // ---- handleMessage validation & missing session ----

    @SuppressWarnings("deprecation")
    @Test
    void handleMessage_blankInputs_throwIllegalArgumentException() {
        // Arrange / Act / Assert
        assertThatThrownBy(() -> service.handleMessage(null, "hi", List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("sessionId");
        assertThatThrownBy(() -> service.handleMessage("  ", "hi", List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.handleMessage("s1", null, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("message");
        assertThatThrownBy(() -> service.handleMessage("s1", "   ", List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        verify(matchingAgentGraph, never()).invoke(anyMap());
    }

    @Test
    void handleMessage_unknownSession_throwsNoSuchElementException() {
        // Arrange
        when(checkpointStore.loadLatestCheckpoint("missing")).thenReturn(Optional.empty());

        // Act / Assert
        assertThatThrownBy(() -> service.handleMessage("missing", "Compare top 3", List.of()))
                .isInstanceOf(NoSuchElementException.class)
                .hasMessageContaining("missing");
    }

    // ---- handleMessage analytical short-circuit intents ----

    @SuppressWarnings("deprecation")
    @Test
    void handleMessage_analyticalQueries_shortCircuitGraphExecution() {
        // Arrange
        MatchingAgentState savedState = new MatchingAgentState(Map.of(
                MatchingAgentState.SESSION_ID, "s1",
                MatchingAgentState.EVALUATIONS, List.of(john, jane),
                MatchingAgentState.JOB_REQUIREMENTS, defaultReqs,
                MatchingAgentState.ITERATION_COUNT, 1
        ));
        when(checkpointStore.loadLatestCheckpoint("s1")).thenReturn(Optional.of(savedState));
        when(recruitmentTools.compareCandidates(List.of("john", "jane")))
                .thenReturn(new ComparisonResult(true, "Comparison complete.", List.of(), List.of()));
        when(recruitmentTools.generateInterviewQuestions("jane")).thenReturn(List.of("Q1", "Q2"));

        // Act
        ChatTurnResponse compare = service.handleMessage("s1", "Compare top 3 side by side", List.of());
        ChatTurnResponse explain = service.handleMessage("s1", "Why did John rank higher than Jane?", List.of());
        ChatTurnResponse questions = service.handleMessage(
                "s1", "Generate interview questions for borderline candidate", List.of()
        );
        ChatTurnResponse end = service.handleMessage("s1", "exit", List.of());

        // Assert
        assertThat(compare.intent()).isEqualTo(UserIntent.COMPARE_CANDIDATES);
        assertThat(compare.comparison().success()).isTrue();

        assertThat(explain.intent()).isEqualTo(UserIntent.EXPLAIN_RANKING);
        assertThat(explain.reply()).contains("John (0.845) ranked ahead of Jane (0.835)");

        assertThat(questions.intent()).isEqualTo(UserIntent.GENERATE_QUESTIONS);
        assertThat(questions.interviewQuestions()).containsExactly("Q1", "Q2");

        assertThat(end.intent()).isEqualTo(UserIntent.END_SESSION);
        assertThat(end.reply()).contains("Session closed");

        verify(matchingAgentGraph, never()).invoke(anyMap());
        verify(checkpointStore, never()).saveCheckpoint(anyString(), anyString(), anyInt(), anyMap());
    }

    @Test
    void handleMessage_compareWithExplicitIds_passesExplicitIdsToTool() {
        // Arrange
        MatchingAgentState savedState = new MatchingAgentState(Map.of(
                MatchingAgentState.SESSION_ID, "s1",
                MatchingAgentState.EVALUATIONS, List.of(john, jane),
                MatchingAgentState.ITERATION_COUNT, 1
        ));
        when(checkpointStore.loadLatestCheckpoint("s1")).thenReturn(Optional.of(savedState));
        when(recruitmentTools.compareCandidates(List.of("jane", "john")))
                .thenReturn(new ComparisonResult(true, "Custom pair", List.of(), List.of()));

        // Act
        ChatTurnResponse res = service.handleMessage("s1", "Compare these two", List.of("jane", "john"));

        // Assert
        assertThat(res.reply()).isEqualTo("Custom pair");
        verify(recruitmentTools).compareCandidates(List.of("jane", "john"));
    }

    @Test
    void handleMessage_explainRanking_usesSnapshotDiffWhenAvailable() {
        // Arrange
        RankSnapshot prev = new RankSnapshot(1, "v1", List.of(
                new RankedCandidate("john", 1, 0.85, 1.0, 0.5, 1.0),
                new RankedCandidate("jane", 2, 0.80, 0.75, 1.0, 1.0)
        ));
        RankSnapshot curr = new RankSnapshot(2, "v2", List.of(
                new RankedCandidate("jane", 1, 0.91, 1.0, 1.0, 1.0),
                new RankedCandidate("john", 2, 0.79, 0.8, 0.5, 1.0)
        ));
        MatchingAgentState savedState = new MatchingAgentState(Map.of(
                MatchingAgentState.SESSION_ID, "s1",
                MatchingAgentState.PREVIOUS_RANK_SNAPSHOT, prev,
                MatchingAgentState.CURRENT_RANK_SNAPSHOT, curr,
                MatchingAgentState.ITERATION_COUNT, 2
        ));
        when(checkpointStore.loadLatestCheckpoint("s1")).thenReturn(Optional.of(savedState));

        // Act
        ChatTurnResponse res = service.handleMessage("s1", "What changed in the ranking?", List.of());

        // Assert
        assertThat(res.intent()).isEqualTo(UserIntent.EXPLAIN_RANKING);
        assertThat(res.reply()).contains("jane").contains("john");
    }

    @Test
    void handleMessage_explainRankingWithInsufficientCandidates_returnsFallbackMessage() {
        // Arrange
        MatchingAgentState savedState = new MatchingAgentState(Map.of(
                MatchingAgentState.SESSION_ID, "s1",
                MatchingAgentState.EVALUATIONS, List.of(john),
                MatchingAgentState.ITERATION_COUNT, 1
        ));
        when(checkpointStore.loadLatestCheckpoint("s1")).thenReturn(Optional.of(savedState));

        // Act
        ChatTurnResponse res = service.handleMessage("s1", "Explain ranking", List.of());

        // Assert
        assertThat(res.reply()).contains("Not enough evaluated candidates");
    }

    @Test
    void handleMessage_generateQuestionsWithNoCandidates_returnsErrorEntry() {
        // Arrange
        MatchingAgentState savedState = new MatchingAgentState(Map.of(
                MatchingAgentState.SESSION_ID, "s1",
                MatchingAgentState.EVALUATIONS, List.of(),
                MatchingAgentState.ITERATION_COUNT, 1
        ));
        when(checkpointStore.loadLatestCheckpoint("s1")).thenReturn(Optional.of(savedState));

        // Act
        ChatTurnResponse res = service.handleMessage("s1", "Generate interview questions for top candidate", List.of());

        // Assert
        assertThat(res.reply()).isEqualTo("No candidate available.");
        assertThat(res.interviewQuestions()).containsExactly("ERROR: No evaluated candidates available yet.");
        verify(recruitmentTools, never()).generateInterviewQuestions(anyString());
    }

    @Test
    void handleMessage_generateQuestionsWithExplicitIdAndNameMatch_resolvesExpectedTarget() {
        // Arrange
        MatchingAgentState savedState = new MatchingAgentState(Map.of(
                MatchingAgentState.SESSION_ID, "s1",
                MatchingAgentState.EVALUATIONS, List.of(john, jane),
                MatchingAgentState.ITERATION_COUNT, 1
        ));
        when(checkpointStore.loadLatestCheckpoint("s1")).thenReturn(Optional.of(savedState));
        when(recruitmentTools.generateInterviewQuestions("jane")).thenReturn(List.of("Ask about Next.js"));

        // Act
        ChatTurnResponse byExplicit = service.handleMessage("s1", "Questions for candidate", List.of("jane"));
        ChatTurnResponse byName = service.handleMessage("s1", "Interview questions for Jane", List.of());

        // Assert
        assertThat(byExplicit.reply()).isEqualTo("Generated screening questions for jane");
        assertThat(byName.reply()).isEqualTo("Generated screening questions for jane");
    }

    // ---- handleMessage graph re-execution intents ----

    @SuppressWarnings({"unchecked", "deprecation"})
    @Test
    void handleMessage_refinement_reInvokesGraphAppendsHistoryAndSavesCheckpoint() {
        // Arrange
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
        when(checkpointStore.loadLatestCheckpoint("s2")).thenReturn(Optional.of(initial));
        when(matchingAgentGraph.invoke(anyMap())).thenReturn(Optional.of(afterRefine));
        ArgumentCaptor<Map<String, Object>> graphInputCaptor = ArgumentCaptor.forClass(Map.class);

        // Act
        ChatTurnResponse response = service.handleMessage("s2", "Actually, also require TypeScript", List.of());

        // Assert
        assertThat(response.intent()).isEqualTo(UserIntent.REFINE_REQUIREMENTS);
        assertThat(response.reply()).contains("sarah moved UP +1");
        assertThat(response.iterationCount()).isEqualTo(2);
        verify(matchingAgentGraph).invoke(graphInputCaptor.capture());
        assertThat(graphInputCaptor.getValue().get(MatchingAgentState.RAW_JD).toString())
                .contains("React engineer 3+ yrs")
                .contains("Refinement: Actually, also require TypeScript");
        assertThat(graphInputCaptor.getValue().get(MatchingAgentState.PENDING_USER_ACTION))
                .isEqualTo("REFINING");
        verify(checkpointStore).saveCheckpoint(eq("s2"), eq("refine_requirements"), eq(2), any());
    }

    @SuppressWarnings("deprecation")
    @Test
    void handleMessage_newJdSearch_savesCheckpointWithNewSearchLabel() {
        // Arrange
        MatchingAgentState initial = new MatchingAgentState(Map.of(
                MatchingAgentState.SESSION_ID, "s3",
                MatchingAgentState.ITERATION_COUNT, 1
        ));
        MatchReport nextReport = new MatchReport(
                "s3", "Java Backend", 50, List.of("john"), List.of(john), null, Instant.now()
        );
        MatchingAgentState nextState = new MatchingAgentState(Map.of(
                MatchingAgentState.SESSION_ID, "s3",
                MatchingAgentState.MATCH_REPORT, nextReport,
                MatchingAgentState.ITERATION_COUNT, 2
        ));
        when(checkpointStore.loadLatestCheckpoint("s3")).thenReturn(Optional.of(initial));
        when(matchingAgentGraph.invoke(anyMap())).thenReturn(Optional.of(nextState));

        // Act
        ChatTurnResponse response = service.handleMessage("s3", "Find Java Spring Boot backend engineers", List.of());

        // Assert
        assertThat(response.intent()).isEqualTo(UserIntent.NEW_JD_SEARCH);
        assertThat(response.reply()).isEqualTo("Updated screening report with 1 candidates.");
        verify(checkpointStore).saveCheckpoint(eq("s3"), eq("new_search"), eq(2), any());
    }

    // ---- getReport ----

    @Test
    void getReport_existingSessionWithReport_returnsReport() {
        // Arrange
        MatchReport report = new MatchReport(
                "s1", "React Dev", 10, List.of("john"), List.of(john), "init", Instant.now()
        );
        MatchingAgentState saved = new MatchingAgentState(Map.of(MatchingAgentState.MATCH_REPORT, report));
        when(checkpointStore.loadLatestCheckpoint("s1")).thenReturn(Optional.of(saved));

        // Act
        MatchReport actual = service.getReport("s1");

        // Assert
        assertThat(actual).isEqualTo(report);
    }

    @Test
    void getReport_missingSessionOrMissingReport_throwsNoSuchElementException() {
        // Arrange
        when(checkpointStore.loadLatestCheckpoint("missing")).thenReturn(Optional.empty());
        when(checkpointStore.loadLatestCheckpoint("empty-report"))
                .thenReturn(Optional.of(new MatchingAgentState(Map.of())));

        // Act / Assert
        assertThatThrownBy(() -> service.getReport("missing"))
                .isInstanceOf(NoSuchElementException.class)
                .hasMessageContaining("Session not found");
        assertThatThrownBy(() -> service.getReport("empty-report"))
                .isInstanceOf(NoSuchElementException.class)
                .hasMessageContaining("No match report generated yet");
    }
}
