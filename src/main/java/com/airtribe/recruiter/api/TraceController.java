package com.airtribe.recruiter.api;

import com.airtribe.recruiter.entities.EventType;
import com.airtribe.recruiter.entities.ExecutionTraceEntity;
import com.airtribe.recruiter.repository.TraceRepository;
import jakarta.validation.constraints.NotBlank;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/sessions/{sessionId}/trace")
public class TraceController {

    private final TraceRepository traceRepository;

    public TraceController(TraceRepository traceRepository) {
        this.traceRepository = traceRepository;
    }

    @GetMapping
    public List<ExecutionTraceEntity> getSessionTrace(
            @PathVariable @NotBlank(message = "sessionId must not be blank") String sessionId,
            @RequestParam(required = false) EventType eventType
    ) {
        if (eventType != null) {
            return traceRepository.findBySessionIdAndEventTypeOrderByCreatedAtAsc(sessionId, eventType);
        }
        return traceRepository.findBySessionIdOrderByCreatedAtAsc(sessionId);
    }
}
