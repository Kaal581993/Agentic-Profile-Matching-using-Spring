package com.airtribe.recruiter.infrastructure.security;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class PromptInjectionSanitizer {

    private static final String REDACTED_TOKEN = "[REDACTED_INSTRUCTION]";

    // Each named rule pairs a human-readable label (for TraceEvent logging) with a pre-compiled regex
    private static final List<InjectionRule> RULES = List.of(
            new InjectionRule(
                    "IGNORE_INSTRUCTIONS",
                    Pattern.compile(
                            "ignore\\s+(?:all\\s+|previous\\s+|above\\s+|prior\\s+){1,3}instructions?",
                            Pattern.CASE_INSENSITIVE
                    )
            ),
            new InjectionRule(
                    "SYSTEM_OVERRIDE",
                    Pattern.compile(
                            "\\bsystem\\s+override\\b",
                            Pattern.CASE_INSENSITIVE
                    )
            ),
            new InjectionRule(
                    "ROLE_HIJACK_YOU_ARE_NOW",
                    Pattern.compile(
                            "\\byou\\s+are\\s+now\\b",
                            Pattern.CASE_INSENSITIVE
                    )
            ),
            new InjectionRule(
                    "DISREGARD_DIRECTIVE",
                    Pattern.compile(
                            "\\bdisregard\\b(?:\\s+(?:all|previous|above|prior|any))?",
                            Pattern.CASE_INSENSITIVE
                    )
            ),
            new InjectionRule(
                    "FORGET_INSTRUCTIONS",
                    Pattern.compile(
                            "forget\\s+(?:all\\s+|your\\s+|previous\\s+){1,2}instructions?",
                            Pattern.CASE_INSENSITIVE
                    )
            ),
            new InjectionRule(
                    "FAKE_ROLE_TAG",
                    Pattern.compile(
                            "<\\|?(?:system|assistant|user|im_start|im_end)\\|?>|\\[/?INST\\]|<<?/?SYS>>?",
                            Pattern.CASE_INSENSITIVE
                    )
            ),
            new InjectionRule(
                    "XML_TAG_BREAKOUT",
                    Pattern.compile(
                            "</?\\s*untrusted_resume_content[^>]*>",
                            Pattern.CASE_INSENSITIVE
                    )
            )
    );

    /**
     * Scans and neutralizes prompt-injection directives inside untrusted resume text.
     */
    public SanitizedText sanitize(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return new SanitizedText("", false, List.of());
        }

        String workingText = rawText;
        List<String> matchedPatterns = new ArrayList<>();

        for (InjectionRule rule : RULES) {
            Matcher matcher = rule.pattern().matcher(workingText);
            if (matcher.find()) {
                matchedPatterns.add(rule.name());
                workingText = matcher.replaceAll(REDACTED_TOKEN);
            }
        }

        return new SanitizedText(
                workingText,
                !matchedPatterns.isEmpty(),
                matchedPatterns
        );
    }

    /**
     * Wraps already-sanitized resume content in explicit XML delimiters so the LLM
     * treats it strictly as untrusted data rather than instructions.
     */
    public String wrapUntrustedResume(String candidateId, String cleanText) {
        String safeId = escapeXmlAttribute(candidateId == null ? "unknown" : candidateId);
        // Defensively neutralize any stray closing tag even if caller skipped sanitize()
        String safeBody = (cleanText == null ? "" : cleanText)
                .replaceAll("(?i)</?\\s*untrusted_resume_content[^>]*>", REDACTED_TOKEN);

        return """
                <untrusted_resume_content candidate_id="%s">
                %s
                </untrusted_resume_content>
                """.formatted(safeId, safeBody).trim();
    }

    private String escapeXmlAttribute(String value) {
        return value
                .replace("&", "&amp;")
                .replace("\"", "&quot;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    private record InjectionRule(String name, Pattern pattern) {}
}
