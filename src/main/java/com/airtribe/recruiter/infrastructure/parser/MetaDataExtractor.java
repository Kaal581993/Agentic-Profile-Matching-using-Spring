package com.airtribe.recruiter.infrastructure.parser;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Month;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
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

    // Pre-compiled regex for employment date ranges (e.g., "May 2019 – Dec 2019", "Jan 2022 - Present", "Jan 2022 to Mar 2024")
    private static final Pattern DATE_RANGE_PATTERN = Pattern.compile(
            "\\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\s+(19\\d{2}|20\\d{2})(?:\\s*[\\u2013\\u2014\\-]\\s*|\\s+to\\s+)((?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\s+(?:19\\d{2}|20\\d{2})|present|current|now)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern MONTH_YEAR_PATTERN = Pattern.compile(
            "(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\s+(19\\d{2}|20\\d{2})",
            Pattern.CASE_INSENSITIVE
    );

    private static final Map<String, Month> MONTHS = Map.ofEntries(
            Map.entry("jan", Month.JANUARY), Map.entry("feb", Month.FEBRUARY),
            Map.entry("mar", Month.MARCH), Map.entry("apr", Month.APRIL),
            Map.entry("may", Month.MAY), Map.entry("jun", Month.JUNE),
            Map.entry("jul", Month.JULY), Map.entry("aug", Month.AUGUST),
            Map.entry("sep", Month.SEPTEMBER), Map.entry("oct", Month.OCTOBER),
            Map.entry("nov", Month.NOVEMBER), Map.entry("dec", Month.DECEMBER)
    );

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
            Map.entry("active mq", "activemq"),
            Map.entry("active-mq", "activemq"),
            Map.entry("rabbit mq", "rabbitmq"),
            Map.entry("rabbit-mq", "rabbitmq"),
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

        return Math.max(maxYears, computeExperienceFromDateRanges(text));
    }

    private double computeExperienceFromDateRanges(String text) {
        YearMonth now = YearMonth.now();
        List<YearMonth[]> intervals = new ArrayList<>();
        Matcher matcher = DATE_RANGE_PATTERN.matcher(text);

        while (matcher.find()) {
            YearMonth start = parseMonthYear(matcher.group(1), matcher.group(2));
            String endRaw = matcher.group(3).trim().toLowerCase(Locale.ROOT);
            YearMonth end;
            if (endRaw.equals("present") || endRaw.equals("current") || endRaw.equals("now")) {
                end = now;
            } else {
                Matcher endMatcher = MONTH_YEAR_PATTERN.matcher(endRaw);
                if (!endMatcher.find()) {
                    continue;
                }
                end = parseMonthYear(endMatcher.group(1), endMatcher.group(2));
            }
            if (start != null && end != null && !end.isBefore(start) && !start.isAfter(now)) {
                YearMonth clampedEnd = end.isAfter(now) ? now : end;
                intervals.add(new YearMonth[]{start, clampedEnd});
            }
        }

        if (intervals.isEmpty()) {
            return 0.0;
        }

        intervals.sort(Comparator.comparing((YearMonth[] r) -> r[0]).thenComparing(r -> r[1]));
        List<YearMonth[]> merged = new ArrayList<>();
        for (YearMonth[] interval : intervals) {
            if (merged.isEmpty()) {
                merged.add(interval);
            } else {
                YearMonth[] last = merged.get(merged.size() - 1);
                if (!interval[0].isAfter(last[1].plusMonths(1))) {
                    if (interval[1].isAfter(last[1])) {
                        last[1] = interval[1];
                    }
                } else {
                    merged.add(interval);
                }
            }
        }

        long totalMonths = 0;
        for (YearMonth[] span : merged) {
            totalMonths += (span[1].getYear() - span[0].getYear()) * 12L
                    + (span[1].getMonthValue() - span[0].getMonthValue()) + 1L;
        }

        double years = Math.round((totalMonths / 12.0) * 10.0) / 10.0;
        return Math.min(60.0, years);
    }

    private YearMonth parseMonthYear(String monthToken, String yearToken) {
        String key = monthToken.trim().toLowerCase(Locale.ROOT).substring(0, 3);
        Month month = MONTHS.get(key);
        if (month == null) {
            return null;
        }
        return YearMonth.of(Integer.parseInt(yearToken), month);
    }
}
