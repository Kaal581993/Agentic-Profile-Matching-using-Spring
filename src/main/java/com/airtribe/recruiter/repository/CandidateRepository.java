package com.airtribe.recruiter.repository;

import com.airtribe.recruiter.entities.CandidateEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CandidateRepository extends JpaRepository<CandidateEntity, String> {

    Optional<CandidateEntity> findByRawTextHash(String rawTextHash);

    boolean existsByRawTextHash(String rawTextHash);

    @Query("SELECT DISTINCT c FROM CandidateEntity c LEFT JOIN FETCH c.skills ORDER BY c.createdAt DESC")
    List<CandidateEntity> findAllWithSkills();
}
