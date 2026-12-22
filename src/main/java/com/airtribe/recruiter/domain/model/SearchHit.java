package com.airtribe.recruiter.domain.model;

public record SearchHit(
    String candidateId,
    String chunkId,
    String chunkText,
    double score
) {
}
