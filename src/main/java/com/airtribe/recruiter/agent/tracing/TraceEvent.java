package com.airtribe.recruiter.agent.tracing;

import com.airtribe.recruiter.entities.EventType; // NODE_START, NODE_END, ERROR, SECURITY_BLOCK, etc.

public record TraceEvent(
        String sessionId,
        String nodeName,
        EventType eventType,
        String inputSummary,
        String outputSummary,
        String errorMessage,
        long durationMs,
        int promptTokens,
        int completionTokens
) {
    public static TraceEvent start(String sessionId, String nodeName, String inputSummary) {
        return new TraceEvent(
                sessionId, nodeName, EventType.NODE_START,
                inputSummary, null, null, 0L, 0, 0
        );
    }

    public static TraceEvent end(
            String sessionId,
            String nodeName,
            String inputSummary,
            String outputSummary,
            long durationMs,
            int promptTokens,
            int completionTokens
    ) {
        return new TraceEvent(
                sessionId, nodeName, EventType.NODE_END,
                inputSummary, outputSummary, null,
                durationMs, promptTokens, completionTokens
        );
    }

    public static TraceEvent error(
            String sessionId,
            String nodeName,
            String inputSummary,
            String errorMessage,
            long durationMs
    ) {
        return new TraceEvent(
                sessionId, nodeName, EventType.ERROR,
                inputSummary, null, errorMessage,
                durationMs, 0, 0
        );
    }
}
