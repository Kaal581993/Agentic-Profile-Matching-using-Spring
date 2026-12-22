package com.airtribe.recruiter.agent.nodes;

import com.airtribe.recruiter.state.MatchingAgentState;
import org.bsc.langgraph4j.action.NodeAction;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
public class ParseNode implements NodeAction<MatchingAgentState> {

    private static final int MIN_JD_LENGTH = 20;

    @Override
    public Map<String, Object> apply(MatchingAgentState state) {
        String raw = state.rawJd().orElse("").trim().replaceAll("\\r\\n", "\n");
        Map<String, Object> delta = new HashMap<>();
        delta.put(MatchingAgentState.RAW_JD, raw);

        if (raw.length() < MIN_JD_LENGTH) {
            delta.put(MatchingAgentState.PENDING_USER_ACTION, "CLARIFY_JD");
            delta.put(
                    MatchingAgentState.CONVERSATION_HISTORY,
                    "Assistant: Please provide more detail (role title, key skills, and minimum years of experience)."
            );
        } else {
            delta.put(MatchingAgentState.PENDING_USER_ACTION, "PROCEED");
        }
        return delta;
    }
}
