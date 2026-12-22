package com.airtribe.recruiter.agent.nodes;

import com.airtribe.recruiter.domain.model.CandidateMatch;
import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.JobRequirements;
import com.airtribe.recruiter.entities.RankSnapshot;
import com.airtribe.recruiter.entities.RankedCandidate;
import com.airtribe.recruiter.entities.ScoringWeights;
import com.airtribe.recruiter.service.strategy.DeepAnalysisStage;
import com.airtribe.recruiter.state.MatchingAgentState;
import org.bsc.langgraph4j.action.NodeAction;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class RankCandidatesNode implements NodeAction<MatchingAgentState> {

    private final DeepAnalysisStage deepAnalysisStage;
    private final SearchResumesNode searchResumesNode;

    public RankCandidatesNode(
            DeepAnalysisStage deepAnalysisStage,
            SearchResumesNode searchResumesNode
    ) {
        this.deepAnalysisStage = deepAnalysisStage;
        this.searchResumesNode = searchResumesNode;
    }

    @Override
    public Map<String, Object> apply(MatchingAgentState state) {
        String sessionId = state.sessionId().orElse("default");
        JobRequirements reqs = state.jobRequirements().orElse(null);
        List<CandidateMatch> matches = searchResumesNode.getCachedMatches(sessionId);

        int nextIteration = state.iterationCount() + 1;
        Map<String, Object> delta = new HashMap<>();
        delta.put(MatchingAgentState.ITERATION_COUNT, nextIteration);

        // Preserve previous snapshot before overwriting current (AGT-02)
        state.currentRankSnapshot()
                .ifPresent(prev -> delta.put(MatchingAgentState.PREVIOUS_RANK_SNAPSHOT, prev));

        if (reqs == null || matches.isEmpty()) {
            delta.put(MatchingAgentState.EVALUATIONS, List.of());
            delta.put(
                    MatchingAgentState.CURRENT_RANK_SNAPSHOT,
                    new RankSnapshot(nextIteration, summarize(reqs), List.of())
            );
            return delta;
        }

        ScoringWeights weights = reqs.scoringWeights();
        List<CandidateEvaluation> evaluations = deepAnalysisStage.execute(new DeepAnalysisStage.Input(
                sessionId,
                reqs,
                matches,
                weights.mustHaveWeight(),
                weights.niceToHaveWeight(),
                weights.experienceWeight()
        ));

        List<RankedCandidate> ordered = new ArrayList<>(evaluations.size());
        for (int i = 0; i < evaluations.size(); i++) {
            CandidateEvaluation e = evaluations.get(i);
            double expScore = DeepAnalysisStage.computeExperienceScore(e.yearsOfExperience(), reqs.minExperience());
            ordered.add(new RankedCandidate(
                    e.candidateId(),
                    i + 1,
                    e.weightedScore(),
                    e.mustHaveMatchRatio(),
                    e.niceToHaveMatchRatio(),
                    expScore
            ));
        }

        delta.put(MatchingAgentState.EVALUATIONS, evaluations);
        delta.put(
                MatchingAgentState.CURRENT_RANK_SNAPSHOT,
                new RankSnapshot(nextIteration, summarize(reqs), ordered)
        );
        return delta;
    }

    private String summarize(JobRequirements reqs) {
        if (reqs == null) {
            return "No requirements";
        }
        return reqs.roleTitle()
                + " | must=" + reqs.mustHaveSkills()
                + " | nice=" + reqs.niceToHaveSkills()
                + " | minYrs=" + reqs.minExperience();
    }
}
