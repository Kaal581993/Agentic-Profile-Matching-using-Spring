
package com.airtribe.recruiter.entities;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;

import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import java.util.Date;

@Entity
@Data
@AllArgsConstructor
@RequiredArgsConstructor
@Table(name = "execution_trace_entity")
public class ExecutionTraceEntity {

    @Id
    @GeneratedValue(
        strategy = GenerationType.UUID,
        unique = true)
    private String traceId;

    @GeneratedValue(
        strategy = GenerationType.UUID,
        unique = true)
    private String agentId;

    @GeneratedValue(
        strategy = GenerationType.UUID,
        unique = true)
    private String sessionId;

    private EventType eventType;
    private String inputSummary;
    private String outputSummary;

    private double durationMs;
    private double promptTokens;
    private double completionTokens;
    private Instant createdAt;
    private Instant updatedAt;

}
