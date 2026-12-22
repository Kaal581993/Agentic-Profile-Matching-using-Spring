package com.airtribe.recruiter.service;

import com.airtribe.recruiter.agent.tools.RecruitmentTools;
import com.airtribe.recruiter.agent.verification.RankDeltaExplainerService;
import com.airtribe.recruiter.api.dto.ChatDtos.ChatTurnResponse;
import com.airtribe.recruiter.domain.model.ComparisonResult;
import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.JobRequirements;
import com.airtribe.recruiter.entities.MatchReport;
import com.airtribe.recruiter.entities.Recommendation;
import com.airtribe.recruiter.infrastructure.persistence.PostgresCheckpointStore;
import com.airtribe.recruiter.service.IntentRouterService.UserIntent;
import com.airtribe.recruiter.state.MatchingAgentState;
import org.bsc.langgraph4j.CompiledGraph;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

@Service
public class ChatSessionService {

    private final CompiledGraph<MatchingAgentState> matchingAgentGraph;
    private final PostgresCheckpointStore checkpointStore;
    private final IntentRouterService intentRouter;
    private final RecruitmentTools recruitmentTools;
    private final RankDeltaExplainerService rankDeltaExplainer;

    public ChatSessionService(
            CompiledGraph<MatchingAgentState> matchingAgentGraph,
            PostgresCheckpointStore checkpointStore,
            IntentRouterService intentRouter,
            RecruitmentTools recruitmentTools,
            RankDeltaExplainerService rankDeltaExplainer
    ) {
        this.matchingAgentGraph = matchingAgentGraph;
        this.checkpointStore = checkpointStore;
        this.intentRouter = intentRouter;
        this.recruitmentTools = recruitmentTools;
        this.rankDeltaExplainer = rankDeltaExplainer;
    }

    public ChatTurnResponse startSession(String jdText) {
        if (jdText == null || jdText.isBlank()) {
            throw new IllegalArgumentException("Job description must not be blank.");
        }
        String sessionId = UUID.randomUUID().toString();
        Map<String, Object> input = new HashMap<>();
        input.put(MatchingAgentState.SESSION_ID, sessionId);
        input.put(MatchingAgentState.RAW_JD, jdText.trim());
        input.put(MatchingAgentState.CONVERSATION_HISTORY, List.of("User: " + jdText.trim()));

        MatchingAgentState finalState = invokeGraph(input);
        checkpointStore.saveCheckpoint(sessionId, "session_start", finalState.iterationCount(), finalState.data());

        MatchReport report = finalState.matchReport().orElse(null);
        String reply = (report != null)
                ? "Screening complete: evaluated " + report.evaluations().size()
                + " candidates out of " + report.totalScreened() + "."
                : "Please provide more details about the role, required skills, and minimum experience.";

        return new ChatTurnResponse(
                sessionId,
                UserIntent.NEW_JD_SEARCH,
                reply,
                report,
                null,
                List.of(),
                finalState.iterationCount()
        );
    }

    public ChatTurnResponse handleMessage(String sessionId, String message, List<String> explicitCandidateIds) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("sessionId must not be blank.");
        }
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("message must not be blank.");
        }

        MatchingAgentState state = checkpointStore.loadLatestCheckpoint(sessionId)
                .orElseThrow(() -> new NoSuchElementException("Session not found: " + sessionId));

        UserIntent intent = intentRouter.classify(message);
        int nextStep = state.iterationCount() + 1;

        return switch (intent) {
            case END_SESSION -> new ChatTurnResponse(
                    sessionId,
                    intent,
                    "Session closed. All checkpoints and execution traces remain persisted for audit.",
                    state.matchReport().orElse(null),
                    null,
                    List.of(),
                    state.iterationCount()
            );

            case COMPARE_CANDIDATES -> {
                List<String> ids = resolveTargetIds(state, explicitCandidateIds, 3);
                ComparisonResult comparison = recruitmentTools.compareCandidates(ids);
                yield new ChatTurnResponse(
                        sessionId,
                        intent,
                        comparison.message(),
                        state.matchReport().orElse(null),
                        comparison,
                        List.of(),
                        state.iterationCount()
                );
            }

            case EXPLAIN_RANKING -> {
                String explanation = buildRankingExplanation(state, message, explicitCandidateIds);
                yield new ChatTurnResponse(
                        sessionId,
                        intent,
                        explanation,
                        state.matchReport().orElse(null),
                        null,
                        List.of(),
                        state.iterationCount()
                );
            }

            case GENERATE_QUESTIONS -> {
                String targetId = resolveQuestionTargetId(state, message, explicitCandidateIds);
                List<String> questions = (targetId == null)
                        ? List.of("ERROR: No evaluated candidates available yet.")
                        : recruitmentTools.generateInterviewQuestions(targetId);
                yield new ChatTurnResponse(
                        sessionId,
                        intent,
                        targetId == null ? "No candidate available." : "Generated screening questions for " + targetId,
                        state.matchReport().orElse(null),
                        null,
                        questions,
                        state.iterationCount()
                );
            }

            case REFINE_REQUIREMENTS -> {
                Map<String, Object> refinedInput = new HashMap<>(state.data());
                String combinedJd = state.rawJd().orElse("") + "\nRefinement: " + message.trim();
                refinedInput.put(MatchingAgentState.RAW_JD, combinedJd);
                refinedInput.put(MatchingAgentState.PENDING_USER_ACTION, "REFINING");
                refinedInput.put(MatchingAgentState.CONVERSATION_HISTORY, mergeMessage(state, "User: " + message.trim()));

                MatchingAgentState refinedState = invokeGraph(refinedInput);
                checkpointStore.saveCheckpoint(sessionId, "refine_requirements", nextStep, refinedState.data());

                MatchReport report = refinedState.matchReport().orElse(null);
                String reply = (report != null && report.rankDeltaExplanation() != null)
                        ? report.rankDeltaExplanation()
                        : "Requirements updated and candidates re-ranked.";

                yield new ChatTurnResponse(
                        sessionId,
                        intent,
                        reply,
                        report,
                        null,
                        List.of(),
                        refinedState.iterationCount()
                );
            }

            case NEW_JD_SEARCH -> {
                Map<String, Object> newInput = new HashMap<>(state.data());
                newInput.put(MatchingAgentState.RAW_JD, message.trim());
                newInput.put(MatchingAgentState.PENDING_USER_ACTION, "PROCEED");
                newInput.put(MatchingAgentState.CONVERSATION_HISTORY, mergeMessage(state, "User: " + message.trim()));

                MatchingAgentState nextState = invokeGraph(newInput);
                checkpointStore.saveCheckpoint(sessionId, "new_search", nextStep, nextState.data());

                MatchReport report = nextState.matchReport().orElse(null);
                String reply = (report != null)
                        ? "Updated screening report with " + report.evaluations().size() + " candidates."
                        : "Please clarify your search criteria.";

                yield new ChatTurnResponse(
                        sessionId,
                        intent,
                        reply,
                        report,
                        null,
                        List.of(),
                        nextState.iterationCount()
                );
            }
        };
    }

    public MatchReport getReport(String sessionId) {
        MatchingAgentState state = checkpointStore.loadLatestCheckpoint(sessionId)
                .orElseThrow(() -> new NoSuchElementException("Session not found: " + sessionId));
        return state.matchReport()
                .orElseThrow(() -> new NoSuchElementException("No match report generated yet for session: " + sessionId));
    }

    @SuppressWarnings("deprecation")
    private MatchingAgentState invokeGraph(Map<String, Object> input) {
        return matchingAgentGraph.invoke(input)
                .orElseThrow(() -> new IllegalStateException("Agent graph returned empty state"));
    }

    private List<String> mergeMessage(MatchingAgentState state, String line) {
        List<String> updated = new ArrayList<>(state.conversationHistory());
        updated.add(line);
        return updated;
    }

    private List<String> resolveTargetIds(
            MatchingAgentState state,
            List<String> explicitIds,
            int defaultCount
    ) {
        if (explicitIds != null && !explicitIds.isEmpty()) {
            return explicitIds;
        }
        return state.evaluations().stream()
                .limit(defaultCount)
                .map(CandidateEvaluation::candidateId)
                .toList();
    }

    private String resolveQuestionTargetId(
            MatchingAgentState state,
            String message,
            List<String> explicitIds
    ) {
        if (explicitIds != null && !explicitIds.isEmpty()) {
            return explicitIds.get(0);
        }
        String lower = message.toLowerCase(Locale.ROOT);
        if (lower.contains("borderline")) {
            Optional<CandidateEvaluation> borderline = state.evaluations().stream()
                    .filter(e -> e.recommendation() == Recommendation.BORDERLINE)
                    .findFirst();
            if (borderline.isPresent()) {
                return borderline.get().candidateId();
            }
        }
        for (CandidateEvaluation eval : state.evaluations()) {
            if (lower.contains(eval.candidateId().toLowerCase(Locale.ROOT))
                    || lower.contains(eval.candidateName().toLowerCase(Locale.ROOT))) {
                return eval.candidateId();
            }
        }
        return state.evaluations().isEmpty() ? null : state.evaluations().get(0).candidateId();
    }

    private String buildRankingExplanation(
            MatchingAgentState state,
            String message,
            List<String> explicitIds
    ) {
        List<CandidateEvaluation> evals = state.evaluations();
        List<CandidateEvaluation> pair = new ArrayList<>();

        if (explicitIds != null && explicitIds.size() >= 2) {
            for (String id : explicitIds) {
                evals.stream()
                        .filter(e -> e.candidateId().equalsIgnoreCase(id))
                        .findFirst()
                        .ifPresent(pair::add);
            }
        } else {
            String lower = message.toLowerCase(Locale.ROOT);
            for (CandidateEvaluation e : evals) {
                if (lower.contains(e.candidateName().toLowerCase(Locale.ROOT))
                        || lower.contains(e.candidateId().toLowerCase(Locale.ROOT))) {
                    pair.add(e);
                }
            }
        }

        if (pair.size() >= 2) {
            JobRequirements reqs = state.jobRequirements().orElse(null);
            double minYears = reqs != null ? reqs.minExperience() : 0.0;
            return rankDeltaExplainer.explainPairwise(
                    pair.get(0),
                    pair.get(1),
                    reqs != null ? reqs.scoringWeights() : null,
                    minYears
            );
        }

        if (state.previousRankSnapshot().isPresent() && state.currentRankSnapshot().isPresent()) {
            return rankDeltaExplainer.explainSnapshotDiff(
                    state.previousRankSnapshot().get(),
                    state.currentRankSnapshot().get()
            );
        }

        if (evals.size() >= 2) {
            JobRequirements reqs = state.jobRequirements().orElse(null);
            double minYears = reqs != null ? reqs.minExperience() : 0.0;
            return rankDeltaExplainer.explainPairwise(
                    evals.get(0),
                    evals.get(1),
                    reqs != null ? reqs.scoringWeights() : null,
                    minYears
            );
        }

        return "Not enough evaluated candidates to explain ranking differences yet.";
    }
}
