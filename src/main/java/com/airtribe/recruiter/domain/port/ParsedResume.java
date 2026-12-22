package com.airtribe.recruiter.domain.port;

import java.util.Map;

public record ParsedResume(
    String sourcePath,
    String fullText,
    Map<String, String> metadata
) {
    public ParsedResume {

        if (sourcePath == null || sourcePath.isBlank()) {
            throw new IllegalArgumentException(
                "sourcePath must not be null or blank"
            );
        }

        fullText = (fullText == null) ? "" : fullText.trim();
        metadata = (metadata == null) ? Map.of() : Map.copyOf(metadata);

    }
}
