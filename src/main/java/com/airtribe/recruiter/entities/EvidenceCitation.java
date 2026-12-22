package com.airtribe.recruiter.entities;

import java.io.Serializable;

public record EvidenceCitation(
    String resumeId,
    String chunkId,
    String sectionName,
    String candidateId,
    String exactQuote,
    boolean verified
) implements Serializable {
}
