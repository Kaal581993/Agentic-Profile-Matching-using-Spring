package com.airtribe.recruiter.agent.nodes;

import com.airtribe.recruiter.state.MatchingAgentState;
import org.bsc.langgraph4j.action.NodeAction;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class HumanFeedbackNode implements NodeAction<MatchingAgentState> {

    private final int maxFeedbackIterations;

    public HumanFeedbackNode(
            @Value("${app.agent.max-feedback-iterations:10}") int maxFeedbackIterations
    ) {
        this.maxFeedbackIterations = maxFeedbackIterations;
    }

    @Override
    public Map<String, Object> apply(MatchingAgentState state) {
        if (state.iterationCount() >= maxFeedbackIterations) {
            return Map.of(
                    MatchingAgentState.PENDING_USER_ACTION, "EXIT",
                    MatchingAgentState.CONVERSATION_HISTORY,
                    "Assistant: Reached maximum refinement iterations (" + maxFeedbackIterations + "). Ending session."
            );
        }

        String action = state.pendingUserAction().orElse("AWAITING_FEEDBACK");
        return Map.of(MatchingAgentState.PENDING_USER_ACTION, action);
    }
}
