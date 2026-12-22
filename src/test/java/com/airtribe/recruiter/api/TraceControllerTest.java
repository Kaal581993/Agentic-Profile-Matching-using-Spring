package com.airtribe.recruiter.api;

import com.airtribe.recruiter.entities.EventType;
import com.airtribe.recruiter.entities.ExecutionTraceEntity;
import com.airtribe.recruiter.repository.TraceRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TraceControllerTest {

    @Test
    void returnsAllOrFilteredTracesWithoutDeletingThem() {
        TraceRepository repo = mock(TraceRepository.class);
        ExecutionTraceEntity start = ExecutionTraceEntity.builder()
                .traceId("t1").sessionId("s1").nodeName("parse_jd")
                .eventType(EventType.NODE_START).createdAt(Instant.now()).build();
        ExecutionTraceEntity blocked = ExecutionTraceEntity.builder()
                .traceId("t2").sessionId("s1").nodeName("round_2_deep_analysis")
                .eventType(EventType.SECURITY_BLOCK).createdAt(Instant.now()).build();

        when(repo.findBySessionIdOrderByCreatedAtAsc("s1")).thenReturn(List.of(start, blocked));
        when(repo.findBySessionIdAndEventTypeOrderByCreatedAtAsc("s1", EventType.SECURITY_BLOCK))
                .thenReturn(List.of(blocked));

        TraceController controller = new TraceController(repo);

        assertThat(controller.getSessionTrace("s1", null)).hasSize(2);
        assertThat(controller.getSessionTrace("s1", EventType.SECURITY_BLOCK))
                .extracting(ExecutionTraceEntity::getTraceId)
                .containsExactly("t2");

        verify(repo).findBySessionIdOrderByCreatedAtAsc("s1");
        verify(repo).findBySessionIdAndEventTypeOrderByCreatedAtAsc("s1", EventType.SECURITY_BLOCK);
    }
}
