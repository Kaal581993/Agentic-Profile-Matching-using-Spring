package com.airtribe.recruiter.agent.tracing;

import com.airtribe.recruiter.entities.EventType;
import com.airtribe.recruiter.entities.ExecutionTraceEntity;
import com.airtribe.recruiter.repository.TraceRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class TraceEventListenerTest {

    @Test
    void persistsAppendOnlyExecutionTraceRows() {
        TraceRepository repo = mock(TraceRepository.class);
        TraceEventListener listener = new TraceEventListener(repo);

        listener.onTraceEvent(TraceEvent.start("sess-1", "parse_jd", "in1"));
        listener.onTraceEvent(TraceEvent.end("sess-1", "parse_jd", "in1", "out1", 42L, 100, 50));

        ArgumentCaptor<ExecutionTraceEntity> captor = ArgumentCaptor.forClass(ExecutionTraceEntity.class);
        verify(repo, times(2)).save(captor.capture());

        assertThat(captor.getAllValues()).hasSize(2);
        assertThat(captor.getAllValues().get(0).getEventType()).isEqualTo(EventType.NODE_START);
        assertThat(captor.getAllValues().get(1).getEventType()).isEqualTo(EventType.NODE_END);
        assertThat(captor.getAllValues().get(1).getDurationMs()).isEqualTo(42L);
        assertThat(captor.getAllValues().get(1).getPromptTokens()).isEqualTo(100);
        assertThat(captor.getAllValues().get(1).getCompletionTokens()).isEqualTo(50);
        assertThat(captor.getAllValues().get(1).getCreatedAt()).isNotNull();
    }
}
