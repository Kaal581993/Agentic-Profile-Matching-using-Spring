package com.airtribe.recruiter.repository;

import com.airtribe.recruiter.entities.CandidateEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CandidateRepository extends JpaRepository<CandidateEntity, String> {

    Optional<CandidateEntity> findByRawTextHash(String rawTextHash);

    boolean existsByRawTextHash(String rawTextHash);
}
