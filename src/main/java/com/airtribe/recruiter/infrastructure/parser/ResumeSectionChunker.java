package com.airtribe.recruiter.infrastructure.parser;

import com.airtribe.recruiter.domain.model.ResumeChunk;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class ResumeSectionChunker {

    private static final int MAX_SECTION_WORDS = 500;
    private static final int WINDOW_WORDS = 400;
    private static final int OVERLAP_WORDS = 50;

    // Matches common resume section headings with optional Markdown '#', bullets, numbering, or trailing ':'
    private static final Pattern SECTION_HEADING_PATTERN = Pattern.compile(
            "^\\s*(?:#+\\s*|\\d+[.)]\\s*)?"
                    + "(summary|professional summary|objective|career objective|"
                    + "skills|technical skills|core competencies|"
                    + "experience|work experience|professional experience|"
                    + "projects|key projects|"
                    + "education|certifications|licenses & certifications)"
                    + "\\s*:?\\s*$",
            Pattern.CASE_INSENSITIVE
    );

    public List<ResumeChunk> chunk(
            String candidateId,
            String fullText,
            double yearsOfExperience,
            List<String> normalizedSkills
    ) {
        if (fullText == null || fullText.isBlank()) {
            return List.of();
        }

        List<SectionBuffer> sections = splitIntoSections(fullText);
        List<ResumeChunk> chunks = new ArrayList<>();
        int chunkIndex = 0;

        for (SectionBuffer section : sections) {
            String sectionText = section.text().trim();
            if (sectionText.isBlank()) {
                continue;
            }

            List<String> textParts = splitIfOversized(sectionText);
            for (String part : textParts) {
                String chunkId = candidateId + "::" + chunkIndex;
                chunks.add(new ResumeChunk(
                        candidateId,
                        chunkId,
                        section.name(),
                        part,
                        yearsOfExperience,
                        normalizedSkills
                ));
                chunkIndex++;
            }
        }

        return chunks;
    }

    private List<SectionBuffer> splitIntoSections(String fullText) {
        List<SectionBuffer> sections = new ArrayList<>();
        String currentSectionName = "Header";
        StringBuilder currentBuffer = new StringBuilder();

        String[] lines = fullText.replace("\r\n", "\n").split("\n");
        for (String line : lines) {
            Matcher matcher = SECTION_HEADING_PATTERN.matcher(line);
            if (matcher.matches()) {
                // Flush the previous section before starting the new one
                if (!currentBuffer.toString().isBlank()) {
                    sections.add(new SectionBuffer(currentSectionName, currentBuffer.toString()));
                }
                currentSectionName = formatHeadingName(matcher.group(1));
                currentBuffer = new StringBuilder();
                currentBuffer.append(line.trim()).append("\n");
            } else {
                currentBuffer.append(line).append("\n");
            }
        }

        // Flush the final section
        if (!currentBuffer.toString().isBlank()) {
            sections.add(new SectionBuffer(currentSectionName, currentBuffer.toString()));
        }

        return sections;
    }

    private List<String> splitIfOversized(String sectionText) {
        String[] words = sectionText.split("\\s+");
        if (words.length <= MAX_SECTION_WORDS) {
            return List.of(sectionText);
        }

        List<String> windows = new ArrayList<>();
        int step = WINDOW_WORDS - OVERLAP_WORDS; // 350 words forward per window
        int start = 0;

        while (start < words.length) {
            int end = Math.min(start + WINDOW_WORDS, words.length);
            String windowText = String.join(" ", Arrays.copyOfRange(words, start, end));
            windows.add(windowText);

            if (end == words.length) {
                break;
            }
            start += step;
        }

        return windows;
    }

    private String formatHeadingName(String rawHeading) {
        String lower = rawHeading.trim().toLowerCase(Locale.ROOT);
        // Normalize minor variants into clean canonical section labels
        if (lower.contains("summary")) return "Summary";
        if (lower.contains("objective")) return "Objective";
        if (lower.contains("skill") || lower.contains("competenc")) return "Skills";
        if (lower.contains("experience")) return "Experience";
        if (lower.contains("project")) return "Projects";
        if (lower.contains("education")) return "Education";
        if (lower.contains("certif")) return "Certifications";
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private record SectionBuffer(String name, String text) {}
}
