package com.airtribe.recruiter.infrastructure.security;

import java.util.List;

public record SanitizedText(
        String cleanText,
        boolean injectionDetected,
        List<String> matchedPatterns
) {
    public SanitizedText {
        cleanText = (cleanText == null) ? "" : cleanText;
        matchedPatterns = (matchedPatterns == null) ? List.of() : List.copyOf(matchedPatterns);
    }
}
