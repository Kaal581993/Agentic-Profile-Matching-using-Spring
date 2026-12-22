package com.airtribe.recruiter.domain.model;

import java.util.List;

public record IngestionReport(
        int ingestedCount,
        int skippedDuplicatesCount,
        int failedCount,
        List<String> failedFiles
) {
    public IngestionReport {
        failedFiles = (failedFiles == null) ? List.of() : List.copyOf(failedFiles);
    }
}
