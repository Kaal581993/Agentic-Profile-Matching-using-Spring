package com.airtribe.recruiter.agent.nodes;

import com.airtribe.recruiter.agent.tools.RecruitmentTools;
import com.airtribe.recruiter.entities.JobRequirements;
import com.airtribe.recruiter.state.MatchingAgentState;
import org.bsc.langgraph4j.action.NodeAction;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
public class ExtractRequirementsNode implements NodeAction<MatchingAgentState> {

    private final RecruitmentTools recruitmentTools;

    public ExtractRequirementsNode(RecruitmentTools recruitmentTools) {
        this.recruitmentTools = recruitmentTools;
    }

    @Override
    public Map<String, Object> apply(MatchingAgentState state) {
        Map<String, Object> delta = new HashMap<>();

        // On iterative refinement, ChatSessionService places the updated JobRequirements directly in state
        if ("REFINING".equals(state.pendingUserAction().orElse("")) && state.jobRequirements().isPresent()) {
            delta.put(MatchingAgentState.PENDING_USER_ACTION, "PROCEED");
            return delta;
        }

        String rawJd = state.rawJd().orElse("");
        if (rawJd.isBlank()) {
            delta.put(MatchingAgentState.PENDING_USER_ACTION, "CLARIFY_JD");
            return delta;
        }

        JobRequirements extracted = recruitmentTools.extractRequirements(rawJd);
        delta.put(MatchingAgentState.JOB_REQUIREMENTS, extracted);
        delta.put(MatchingAgentState.PENDING_USER_ACTION, "PROCEED");
        return delta;
    }
}
