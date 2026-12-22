package com.airtribe.recruiter.infrastructure.persistence;

import com.airtribe.recruiter.entities.AgentCheckpointEntity;
import com.airtribe.recruiter.repository.CheckpointRepository;
import com.airtribe.recruiter.state.MatchingAgentState;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

@Component
public class PostgresCheckpointStore {

    private static final TypeReference<Map<String, Object>> STATE_MAP_TYPE =
            new TypeReference<>() {};

    private final CheckpointRepository checkpointRepository;
    private final JsonMapper jsonMapper;

    public PostgresCheckpointStore(
            CheckpointRepository checkpointRepository,
            JsonMapper jsonMapper
    ) {
        this.checkpointRepository = checkpointRepository;
        this.jsonMapper = jsonMapper;
    }

    public AgentCheckpointEntity saveCheckpoint(
            String sessionId,
            String nodeName,
            int stepIndex,
            Map<String, Object> stateData
    ) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("sessionId must not be null or blank");
        }

        String stateJson = jsonMapper.writeValueAsString(stateData == null ? Map.of() : stateData);

        AgentCheckpointEntity entity = AgentCheckpointEntity.builder()
                .sessionId(sessionId)
                .nodeName(nodeName)
                .stepIndex(stepIndex)
                .serializedStateJson(stateJson)
                .createdAt(Instant.now())
                .build();

        return checkpointRepository.save(entity);
    }

    public Optional<MatchingAgentState> loadLatestCheckpoint(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }

        return checkpointRepository
                .findTopBySessionIdOrderByStepIndexDesc(sessionId)
                .map(entity -> {
                    Map<String, Object> data = jsonMapper.readValue(entity.getSerializedStateJson(), STATE_MAP_TYPE);
                    return new MatchingAgentState(data);
                });
    }
}
