package com.airtribe.recruiter.agent.tracing;

import com.airtribe.recruiter.entities.EventType;
import com.airtribe.recruiter.state.MatchingAgentState;
import org.bsc.langgraph4j.action.NodeAction;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TracedNodeActionTest {

    @Test
    void publishesStartAndEndOnSuccess() throws Exception {
        List<TraceEvent> events = new ArrayList<>();
        ApplicationEventPublisher publisher = e -> events.add((TraceEvent) e);

        NodeAction<MatchingAgentState> okNode = state -> Map.of(MatchingAgentState.ITERATION_COUNT, 1);
        TracedNodeAction traced = TracedNodeAction.wrap("score_node", okNode, publisher);

        MatchingAgentState state = new MatchingAgentState(Map.of(MatchingAgentState.SESSION_ID, "sess-1"));
        Map<String, Object> result = traced.apply(state);

        assertEquals(1, result.get(MatchingAgentState.ITERATION_COUNT));
        assertEquals(2, events.size());
        assertEquals(EventType.NODE_START, events.get(0).eventType());
        assertEquals(EventType.NODE_END, events.get(1).eventType());
        assertEquals("sess-1", events.get(0).sessionId());
        assertEquals("score_node", events.get(1).nodeName());
        assertTrue(events.get(1).durationMs() >= 0);
    }

    @Test
    void publishesErrorAndRethrowsOnFailure() {
        List<TraceEvent> events = new ArrayList<>();
        ApplicationEventPublisher publisher = e -> events.add((TraceEvent) e);

        NodeAction<MatchingAgentState> failingNode = state -> {
            throw new IllegalStateException("LLM timeout");
        };
        TracedNodeAction traced = TracedNodeAction.wrap("eval_node", failingNode, publisher);

        MatchingAgentState state = new MatchingAgentState(Map.of(MatchingAgentState.SESSION_ID, "sess-2"));
        assertThrows(IllegalStateException.class, () -> traced.apply(state));

        assertEquals(2, events.size());
        assertEquals(EventType.NODE_START, events.get(0).eventType());
        assertEquals(EventType.ERROR, events.get(1).eventType());
        assertTrue(events.get(1).errorMessage().contains("LLM timeout"));
    }
}
