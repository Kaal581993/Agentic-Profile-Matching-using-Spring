package com.airtribe.recruiter.agent.nodes;

import com.airtribe.recruiter.agent.verification.RankDeltaExplainerService;
import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.JobRequirements;
import com.airtribe.recruiter.entities.MatchReport;
import com.airtribe.recruiter.repository.CandidateRepository;
import com.airtribe.recruiter.service.strategy.FinalDecisionStage;
import com.airtribe.recruiter.state.MatchingAgentState;
import org.bsc.langgraph4j.action.NodeAction;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class GenerateReportNode implements NodeAction<MatchingAgentState> {

    private final FinalDecisionStage finalDecisionStage;
    private final RankDeltaExplainerService rankDeltaExplainer;
    private final CandidateRepository candidateRepository;

    public GenerateReportNode(
            FinalDecisionStage finalDecisionStage,
            RankDeltaExplainerService rankDeltaExplainer,
            CandidateRepository candidateRepository
    ) {
        this.finalDecisionStage = finalDecisionStage;
        this.rankDeltaExplainer = rankDeltaExplainer;
        this.candidateRepository = candidateRepository;
    }

    @Override
    public Map<String, Object> apply(MatchingAgentState state) {
        String sessionId = state.sessionId().orElse("default");
        List<CandidateEvaluation> decided = finalDecisionStage.execute(state.evaluations());

        String deltaExplanation = rankDeltaExplainer.explainSnapshotDiff(
                state.previousRankSnapshot().orElse(null),
                state.currentRankSnapshot().orElse(null)
        );

        String jdSummary = state.jobRequirements()
                .map(JobRequirements::roleTitle)
                .orElseGet(() -> state.rawJd().orElse("No JD provided"));

        int totalScreened = (int) Math.max(candidateRepository.count(), state.candidatePoolIds().size());

        MatchReport report = new MatchReport(
                sessionId,
                jdSummary,
                totalScreened,
                state.candidatePoolIds(),
                decided,
                deltaExplanation,
                Instant.now()
        );

        Map<String, Object> delta = new HashMap<>();
        delta.put(MatchingAgentState.EVALUATIONS, decided);
        delta.put(MatchingAgentState.MATCH_REPORT, report);
        delta.put(MatchingAgentState.PENDING_USER_ACTION, "AWAITING_FEEDBACK");
        delta.put(
                MatchingAgentState.CONVERSATION_HISTORY,
                "Assistant: Generated report with " + decided.size() + " evaluated candidates. " + deltaExplanation
        );
        return delta;
    }
}
