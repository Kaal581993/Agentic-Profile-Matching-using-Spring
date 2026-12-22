package com.airtribe.recruiter.repository;

import com.airtribe.recruiter.entities.CandidateEvaluation;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class InMemoryCandidateEvaluationRepository implements CandidateEvaluationRepository {

    private final Map<String, CandidateEvaluation> store = new ConcurrentHashMap<>();

    @Override
    public void save(CandidateEvaluation evaluation) {
        if (evaluation != null && evaluation.candidateId() != null && !evaluation.candidateId().isBlank()) {
            store.put(evaluation.candidateId(), evaluation);
        }
    }

    @Override
    public Optional<CandidateEvaluation> findByCandidateId(String candidateId) {
        if (candidateId == null || candidateId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(store.get(candidateId.trim()));
    }

    @Override
    public List<CandidateEvaluation> findAll() {
        return List.copyOf(store.values());
    }
}
