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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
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

    @Mock private CompiledGraph<MatchingAgentState> graph;
    @Mock private PostgresCheckpointStore checkpointStore;
    @Mock private RecruitmentTools recruitmentTools;

    private ChatSessionService service;
    private CandidateEvaluation john;
    private CandidateEvaluation jane;
    private JobRequirements defaultReqs;

    @BeforeEach
    void setUp() {
        service = new ChatSessionService(
                graph, checkpointStore, new IntentRouterService(), recruitmentTools, new RankDeltaExplainerService()
        );
        john = eval("john", "John", 4.0, 1.0, 0.5, 0.845, Recommendation.HIRE);
        jane = eval("jane", "Jane", 5.0, 0.75, 1.0, 0.835, Recommendation.BORDERLINE);
        defaultReqs = new JobRequirements(
                "React Dev", List.of("React"), List.of(), 3.0, null, List.of(), ScoringWeights.defaults()
        );
    }

    // ---- startSession ----

    @Test
    void startSession_withReport_savesCheckpointAndReturnsSummary() {
        // Arrange
        MatchReport rpt = report("sess-1", 120, List.of(john, jane), "init");
        stubGraph(Map.of(MatchingAgentState.MATCH_REPORT, rpt, MatchingAgentState.ITERATION_COUNT, 1));

        // Act
        ChatTurnResponse res = service.startSession("  Senior React Developer 3+ years  ");

        // Assert
        assertThat(res.sessionId()).isNotBlank();
        assertThat(res.intent()).isEqualTo(UserIntent.NEW_JD_SEARCH);
        assertThat(res.reply()).isEqualTo("Screening complete: evaluated 2 candidates out of 120.");
        assertThat(res.report()).isEqualTo(rpt);
        assertThat(res.iterationCount()).isEqualTo(1);
        verify(checkpointStore).saveCheckpoint(eq(res.sessionId()), eq("session_start"), eq(1), anyMap());
    }

    @Test
    void startSession_withoutReport_returnsClarificationReply() {
        // Arrange
        stubGraph(Map.of(MatchingAgentState.ITERATION_COUNT, 0));

        // Act
        ChatTurnResponse res = service.startSession("Need a developer");

        // Assert
        assertThat(res.report()).isNull();
        assertThat(res.reply()).contains("Please provide more details");
        verify(checkpointStore).saveCheckpoint(eq(res.sessionId()), eq("session_start"), eq(0), anyMap());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void startSession_blankJd_throwsIllegalArgumentException(String jd) {
        // Act / Assert
        assertThatThrownBy(() -> service.startSession(jd))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Job description");
        verify(checkpointStore, never()).saveCheckpoint(anyString(), anyString(), anyInt(), anyMap());
    }

    @SuppressWarnings("deprecation")
    @Test
    void startSession_emptyGraphState_throwsIllegalStateException() {
        // Arrange
        when(graph.invoke(anyMap())).thenReturn(Optional.empty());

        // Act / Assert
        assertThatThrownBy(() -> service.startSession("Senior Java Engineer 5+ years"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("empty state");
        verify(checkpointStore, never()).saveCheckpoint(anyString(), anyString(), anyInt(), anyMap());
    }

    // ---- handleMessage validation & missing session ----

    @SuppressWarnings("deprecation")
    @ParameterizedTest
    @CsvSource(value = {"null,hi,sessionId", "'  ',hi,sessionId", "s1,null,message", "s1,'   ',message"}, nullValues = "null")
    void handleMessage_blankInputs_throwIllegalArgumentException(String sessionId, String message, String field) {
        // Act / Assert
        assertThatThrownBy(() -> service.handleMessage(sessionId, message, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(field);
        verify(graph, never()).invoke(anyMap());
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
        stubSession("s1", Map.of(
                MatchingAgentState.SESSION_ID, "s1",
                MatchingAgentState.EVALUATIONS, List.of(john, jane),
                MatchingAgentState.JOB_REQUIREMENTS, defaultReqs,
                MatchingAgentState.ITERATION_COUNT, 1
        ));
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
        assertThat(explain.reply()).contains("John (0.845) ranked ahead of Jane (0.835)");
        assertThat(questions.interviewQuestions()).containsExactly("Q1", "Q2");
        assertThat(end.intent()).isEqualTo(UserIntent.END_SESSION);
        assertThat(end.reply()).contains("Session closed");
        verify(graph, never()).invoke(anyMap());
        verify(checkpointStore, never()).saveCheckpoint(anyString(), anyString(), anyInt(), anyMap());
    }

    @Test
    void handleMessage_compareWithExplicitIds_passesExplicitIdsToTool() {
        // Arrange
        stubSession("s1", Map.of(MatchingAgentState.EVALUATIONS, List.of(john, jane), MatchingAgentState.ITERATION_COUNT, 1));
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
        stubSession("s1", Map.of(
                MatchingAgentState.PREVIOUS_RANK_SNAPSHOT, prev,
                MatchingAgentState.CURRENT_RANK_SNAPSHOT, curr,
                MatchingAgentState.ITERATION_COUNT, 2
        ));

        // Act
        ChatTurnResponse res = service.handleMessage("s1", "What changed in the ranking?", List.of());

        // Assert
        assertThat(res.intent()).isEqualTo(UserIntent.EXPLAIN_RANKING);
        assertThat(res.reply()).contains("jane").contains("john");
    }

    @Test
    void handleMessage_explainRankingWithInsufficientCandidates_returnsFallbackMessage() {
        // Arrange
        stubSession("s1", Map.of(MatchingAgentState.EVALUATIONS, List.of(john), MatchingAgentState.ITERATION_COUNT, 1));

        // Act
        ChatTurnResponse res = service.handleMessage("s1", "Explain ranking", List.of());

        // Assert
        assertThat(res.reply()).contains("Not enough evaluated candidates");
    }

    @Test
    void handleMessage_generateQuestionsWithNoCandidates_returnsErrorEntry() {
        // Arrange
        stubSession("s1", Map.of(MatchingAgentState.EVALUATIONS, List.of(), MatchingAgentState.ITERATION_COUNT, 1));

        // Act
        ChatTurnResponse res = service.handleMessage("s1", "Generate interview questions for top candidate", List.of());

        // Assert
        assertThat(res.reply()).isEqualTo("No candidate available.");
        assertThat(res.interviewQuestions()).containsExactly("ERROR: No evaluated candidates available yet.");
        verify(recruitmentTools, never()).generateInterviewQuestions(anyString());
    }

    @Test
    void handleMessage_generateQuestionsByExplicitIdAndName_resolvesTarget() {
        // Arrange
        stubSession("s1", Map.of(MatchingAgentState.EVALUATIONS, List.of(john, jane), MatchingAgentState.ITERATION_COUNT, 1));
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
        stubSession("s2", Map.of(
                MatchingAgentState.SESSION_ID, "s2",
                MatchingAgentState.RAW_JD, "React engineer 3+ yrs",
                MatchingAgentState.ITERATION_COUNT, 1
        ));
        stubGraph(Map.of(
                MatchingAgentState.MATCH_REPORT, report("s2", 100, List.of(), "sarah moved UP +1"),
                MatchingAgentState.ITERATION_COUNT, 2
        ));
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);

        // Act
        ChatTurnResponse res = service.handleMessage("s2", "Actually, also require TypeScript", List.of());

        // Assert
        assertThat(res.intent()).isEqualTo(UserIntent.REFINE_REQUIREMENTS);
        assertThat(res.reply()).contains("sarah moved UP +1");
        assertThat(res.iterationCount()).isEqualTo(2);
        verify(graph).invoke(captor.capture());
        assertThat(captor.getValue().get(MatchingAgentState.RAW_JD).toString())
                .contains("React engineer 3+ yrs")
                .contains("Refinement: Actually, also require TypeScript");
        assertThat(captor.getValue().get(MatchingAgentState.PENDING_USER_ACTION)).isEqualTo("REFINING");
        verify(checkpointStore).saveCheckpoint(eq("s2"), eq("refine_requirements"), eq(2), any());
    }

    @Test
    void handleMessage_newJdSearch_savesNewSearchCheckpoint() {
        // Arrange
        stubSession("s3", Map.of(MatchingAgentState.SESSION_ID, "s3", MatchingAgentState.ITERATION_COUNT, 1));
        stubGraph(Map.of(
                MatchingAgentState.MATCH_REPORT, report("s3", 50, List.of(john), null),
                MatchingAgentState.ITERATION_COUNT, 2
        ));

        // Act
        ChatTurnResponse res = service.handleMessage("s3", "Find Java Spring Boot backend engineers", List.of());

        // Assert
        assertThat(res.intent()).isEqualTo(UserIntent.NEW_JD_SEARCH);
        assertThat(res.reply()).isEqualTo("Updated screening report with 1 candidates.");
        verify(checkpointStore).saveCheckpoint(eq("s3"), eq("new_search"), eq(2), any());
    }

    // ---- getReport ----

    @Test
    void getReport_existingSessionWithReport_returnsReport() {
        // Arrange
        MatchReport expected = report("s1", 10, List.of(john), "init");
        stubSession("s1", Map.of(MatchingAgentState.MATCH_REPORT, expected));

        // Act / Assert
        assertThat(service.getReport("s1")).isEqualTo(expected);
    }

    @Test
    void getReport_missingSessionOrReport_throwsNoSuchElementException() {
        // Arrange
        when(checkpointStore.loadLatestCheckpoint("missing")).thenReturn(Optional.empty());
        stubSession("empty-report", Map.of());

        // Act / Assert
        assertThatThrownBy(() -> service.getReport("missing"))
                .isInstanceOf(NoSuchElementException.class)
                .hasMessageContaining("Session not found");
        assertThatThrownBy(() -> service.getReport("empty-report"))
                .isInstanceOf(NoSuchElementException.class)
                .hasMessageContaining("No match report generated yet");
    }

    // ---- compact test fixtures ----

    private void stubSession(String sessionId, Map<String, Object> data) {
        when(checkpointStore.loadLatestCheckpoint(sessionId)).thenReturn(Optional.of(new MatchingAgentState(data)));
    }

    @SuppressWarnings("deprecation")
    private void stubGraph(Map<String, Object> data) {
        when(graph.invoke(anyMap())).thenReturn(Optional.of(new MatchingAgentState(data)));
    }

    private static MatchReport report(String id, int total, List<CandidateEvaluation> evals, String delta) {
        return new MatchReport(id, "Role", total, evals.stream().map(CandidateEvaluation::candidateId).toList(), evals, delta, Instant.now());
    }

    private static CandidateEvaluation eval(
            String id, String name, double yrs, double must, double nice, double score, Recommendation rec
    ) {
        return new CandidateEvaluation(id, "r-" + id, name, yrs, must, nice, score, Round.ROUND_3, rec, List.of(), List.of(), List.of(), List.of());
    }
}
