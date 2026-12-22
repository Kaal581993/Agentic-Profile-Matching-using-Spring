package com.airtribe.recruiter.agent.nodes;

import com.airtribe.recruiter.domain.model.CandidateMatch;
import com.airtribe.recruiter.entities.JobRequirements;
import com.airtribe.recruiter.service.strategy.InitialScreenStage;
import com.airtribe.recruiter.state.MatchingAgentState;
import org.bsc.langgraph4j.action.NodeAction;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class SearchResumesNode implements NodeAction<MatchingAgentState> {

    private final InitialScreenStage initialScreenStage;
    private final Map<String, List<CandidateMatch>> sessionShortlists = new ConcurrentHashMap<>();

    public SearchResumesNode(InitialScreenStage initialScreenStage) {
        this.initialScreenStage = initialScreenStage;
    }

    @Override
    public Map<String, Object> apply(MatchingAgentState state) {
        JobRequirements reqs = state.jobRequirements().orElse(null);
        if (reqs == null) {
            return Map.of(MatchingAgentState.CANDIDATE_POOL_IDS, List.of());
        }

        List<CandidateMatch> topMatches = initialScreenStage.execute(reqs);
        String sessionId = state.sessionId().orElse("default");
        sessionShortlists.put(sessionId, topMatches);

        List<String> poolIds = topMatches.stream()
                .map(CandidateMatch::candidateId)
                .toList();

        return Map.of(MatchingAgentState.CANDIDATE_POOL_IDS, poolIds);
    }

    public List<CandidateMatch> getCachedMatches(String sessionId) {
        return sessionShortlists.getOrDefault(sessionId == null ? "default" : sessionId, List.of());
    }

    public void putCachedMatches(String sessionId, List<CandidateMatch> matches) {
        sessionShortlists.put(sessionId == null ? "default" : sessionId, matches == null ? List.of() : matches);
    }
}
