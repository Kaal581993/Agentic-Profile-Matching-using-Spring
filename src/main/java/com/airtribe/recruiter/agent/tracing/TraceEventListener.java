package com.airtribe.recruiter.agent.tracing;

import com.airtribe.recruiter.entities.ExecutionTraceEntity;
import com.airtribe.recruiter.repository.TraceRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class TraceEventListener {

    private final TraceRepository traceRepository;

    public TraceEventListener(TraceRepository traceRepository) {
        this.traceRepository = traceRepository;
    }

    @EventListener
    public void onTraceEvent(TraceEvent event) {
        ExecutionTraceEntity row = new ExecutionTraceEntity();
        row.setSessionId(event.sessionId());
        row.setNodeName(event.nodeName());
        row.setEventType(event.eventType());
        row.setInputSummary(event.inputSummary());
        row.setOutputSummary(event.outputSummary());
        row.setErrorMessage(event.errorMessage());
        row.setDurationMs(event.durationMs());
        row.setPromptTokens(event.promptTokens());
        row.setCompletionTokens(event.completionTokens());
        row.setCreatedAt(Instant.now());

        // Append-only: always save a new row, never overwrite or delete
        traceRepository.save(row);
    }
}
