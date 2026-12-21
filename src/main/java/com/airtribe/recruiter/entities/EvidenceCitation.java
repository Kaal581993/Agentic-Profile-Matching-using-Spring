package com.airtribe.recruiter.entities;

public record EvidenceCitation(
    String resumeId,
    String chunkId,
    String sectionName,
    String candidateId,
    String exactQuote,
    boolean verified
) {
}
