package com.airtribe.recruiter.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(
    name = "agent_checkpoints",
    indexes = {
        @Index(name = "idx_checkpoint_session_step", columnList = "session_id, step_index")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AgentCheckpointEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "checkpoint_id", nullable = false, updatable = false)
    private String checkpointId;

    @Column(name = "session_id", nullable = false)
    private String sessionId;

    @Column(name = "node_name", nullable = false)
    private String nodeName;

    @Column(name = "step_index", nullable = false)
    private int stepIndex;

    @Column(name = "serialized_state_json", columnDefinition = "TEXT", nullable = false)
    private String serializedStateJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
