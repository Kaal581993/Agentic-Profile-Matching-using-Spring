package com.airtribe.recruiter.infrastructure.persistence;

import com.airtribe.recruiter.entities.AgentCheckpointEntity;
import com.airtribe.recruiter.repository.CheckpointRepository;
import com.airtribe.recruiter.state.MatchingAgentState;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PostgresCheckpointStoreTest {

    @Test
    void roundTripsStateThroughJsonAndRestoresMatchingAgentState() {
        CheckpointRepository repo = Mockito.mock(CheckpointRepository.class);
        JsonMapper mapper = JsonMapper.builder().build();
        PostgresCheckpointStore store = new PostgresCheckpointStore(repo, mapper);

        // Capture whatever entity saveCheckpoint writes
        final AgentCheckpointEntity[] savedHolder = new AgentCheckpointEntity[1];
        when(repo.save(any(AgentCheckpointEntity.class))).thenAnswer(inv -> {
            savedHolder[0] = inv.getArgument(0);
            return savedHolder[0];
        });

        Map<String, Object> stateData = Map.of(
                MatchingAgentState.SESSION_ID, "sess-42",
                MatchingAgentState.ITERATION_COUNT, 2,
                MatchingAgentState.CONVERSATION_HISTORY, List.of("Find Java devs", "Filter >= 3 yrs")
        );

        store.saveCheckpoint("sess-42", "retrieve_candidates", 3, stateData);
        assertNotNull(savedHolder[0]);
        assertEquals(3, savedHolder[0].getStepIndex());
        assertNotNull(savedHolder[0].getCreatedAt());

        when(repo.findTopBySessionIdOrderByStepIndexDesc("sess-42"))
                .thenReturn(Optional.of(savedHolder[0]));

        Optional<MatchingAgentState> restored = store.loadLatestCheckpoint("sess-42");
        assertTrue(restored.isPresent());
        assertEquals("sess-42", restored.get().sessionId().orElseThrow());
        assertEquals(2, restored.get().iterationCount());
        assertEquals(2, restored.get().conversationHistory().size());
    }

    @Test
    void returnsEmptyForUnknownSession() {
        CheckpointRepository repo = Mockito.mock(CheckpointRepository.class);
        when(repo.findTopBySessionIdOrderByStepIndexDesc("missing")).thenReturn(Optional.empty());

        PostgresCheckpointStore store = new PostgresCheckpointStore(repo, JsonMapper.builder().build());
        assertTrue(store.loadLatestCheckpoint("missing").isEmpty());
    }
}
