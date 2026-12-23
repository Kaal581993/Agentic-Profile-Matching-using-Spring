package com.airtribe.recruiter.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class ResumeDtos {

    private ResumeDtos() {
    }

    public record CandidateSummary(
            String id,
            String name,
            double totalExperience,
            List<String> skills,
            String rawTextHash,
            Instant createdAt
    ) {
        public CandidateSummary {
            skills = (skills == null) ? List.of() : List.copyOf(skills);
        }
    }

    public record TextResumeRequest(
            @NotBlank(message = "Candidate or file name is required")
            @Size(max = 120, message = "Name must be at most 120 characters")
            String name,
            @NotBlank(message = "Resume content is required")
            @Size(max = 200_000, message = "Resume content exceeds maximum length")
            String content
    ) {
    }

    public record IngestDirectoryRequest(
            String directoryPath
    ) {
    }
}
