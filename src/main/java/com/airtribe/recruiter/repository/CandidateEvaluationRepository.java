package com.airtribe.recruiter.repository;

import com.airtribe.recruiter.entities.CandidateEvaluation;

import java.util.List;
import java.util.Optional;

public interface CandidateEvaluationRepository {

    void save(CandidateEvaluation evaluation);

    Optional<CandidateEvaluation> findByCandidateId(String candidateId);

    List<CandidateEvaluation> findAll();
}
