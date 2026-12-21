package com.airtribe.recruiter.repository;

import com.airtribe.recruiter.entities.AgentCheckpointEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CheckpointRepository extends JpaRepository<AgentCheckpointEntity, String> {

    Optional<AgentCheckpointEntity> findTopBySessionIdOrderByStepIndexDesc(String sessionId);

    List<AgentCheckpointEntity> findBySessionIdOrderByStepIndexAsc(String sessionId);
}
