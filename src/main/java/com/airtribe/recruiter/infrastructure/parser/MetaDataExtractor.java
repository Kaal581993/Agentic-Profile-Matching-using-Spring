package com.airtribe.recruiter.infrastructure.parser;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class MetaDataExtractor {

    // Pre-compiled regex for explicit experience statements (e.g., "3.5+ years", "5 yrs", "2.9 year")
    private static final Pattern YEARS_EXPERIENCE_PATTERN = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*\\+?\\s*(?:years?|yrs?)\\b",
            Pattern.CASE_INSENSITIVE
    );
    // This regex matches years of experience with
    //  optional "+" and "year" suffix

    // Explicit alias table for common punctuation / naming variants
    private static final Map<String, String> SKILL_ALIASES = Map.ofEntries(
            Map.entry("react.js", "react"),
            Map.entry("reactjs", "react"),
            Map.entry("node.js", "nodejs"),
            Map.entry("node", "nodejs"),
            Map.entry("vue.js", "vue"),
            Map.entry("vuejs", "vue"),
            Map.entry("next.js", "nextjs"),
            Map.entry("express.js", "expressjs"),
            Map.entry("spring-boot", "spring boot"),
            Map.entry("springboot", "spring boot"),
            Map.entry("postgresql", "postgres"),
            Map.entry("k8s", "kubernetes")
    );

    /**
     * Computes a deterministic SHA-256 hex digest of the given text.
     * Same text produces the exact same hash even if the resume file is
     * renamed (RET-06).
     */
    public String computeSha256(String text) {
        if (text == null) {
            return "";
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            // Normalize line endings / outer whitespace so minor copy differences don't change the hash
            String canonical = text.replace("\r\n", "\n").trim();
            byte[] hashBytes = digest.digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available in JVM", e);
        }
    }

    /**
     * Normalizes raw skill strings while preserving meaningful symbols like "c++" and "c#" (RET-02).
     */
    public String normalizeSkill(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }

        // 1. Lowercase with ROOT locale (avoids Turkish/locale-specific casing bugs) and collapse spaces
        String cleaned = raw.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ");

        // 2. Preserve C++ and C# before any punctuation cleanup
        if (cleaned.equals("c++") || cleaned.equals("c#") || cleaned.equals("f#")) {
            return cleaned;
        }

        // 3. Direct alias lookup (catches "react.js", "node.js", "reactjs", etc.)
        if (SKILL_ALIASES.containsKey(cleaned)) {
            return SKILL_ALIASES.get(cleaned);
        }

        // 4. Strip trailing punctuation (e.g., "java," or "python.") while keeping +, #, and . inside words
        cleaned = cleaned.replaceAll("[,;:()\\[\\]]+$", "").trim();

        // Check alias table one more time after trailing-punctuation cleanup
        return SKILL_ALIASES.getOrDefault(cleaned, cleaned);
    }

    /**
     * Extracts the highest explicit years-of-experience value as a double
     * so boundaries like 2.9 vs 3.0 remain exact (RET-03).
     */
    public double extractYearsOfExperience(String text) {
        if (text == null || text.isBlank()) {
            return 0.0;
        }

        Matcher matcher = YEARS_EXPERIENCE_PATTERN.matcher(text);
        double maxYears = 0.0;

        while (matcher.find()) {
            try {
                double candidate = Double.parseDouble(matcher.group(1));
                // Guard against absurd matches (e.g., "2024 years" or typos)
                if (candidate >= 0.0 && candidate <= 60.0 && candidate > maxYears) {
                    maxYears = candidate;
                }
            } catch (NumberFormatException ignored) {
                // Skip unparseable match safely
            }
        }

        return maxYears;
    }
}
