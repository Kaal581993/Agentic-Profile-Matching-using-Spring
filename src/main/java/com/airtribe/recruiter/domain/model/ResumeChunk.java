package com.airtribe.recruiter.domain.model;

import java.util.List;



/**
 * Represents a chunk of a resume, including its candidate ID,
 * chunk ID, section name, text, years of experience, and normalized skills.
 */
public record ResumeChunk(
        String candidateId,
        String chunkId,
        String sectionName,
        String text,
        double yearsOfExperience,
        List<String> normalizedSkills
) {
    public ResumeChunk {
        if (candidateId == null || candidateId.isBlank()) {
            throw new IllegalArgumentException("candidateId must not be null or blank");
        }
        if (chunkId == null || chunkId.isBlank()) {
            throw new IllegalArgumentException("chunkId must not be null or blank");
        }
        sectionName = (sectionName == null || sectionName.isBlank()) ? "Header" : sectionName.trim();
        text = (text == null) ? "" : text.trim();
        normalizedSkills = (normalizedSkills == null) ? List.of() : List.copyOf(normalizedSkills);
    }
}
