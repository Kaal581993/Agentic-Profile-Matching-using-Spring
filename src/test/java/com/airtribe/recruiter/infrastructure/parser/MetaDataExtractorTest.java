package com.airtribe.recruiter.infrastructure.parser;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MetaDataExtractorTest {

    private final MetaDataExtractor extractor = new MetaDataExtractor();

    @Test
    void sha256MatchesForIdenticalContent() {
        String h1 = extractor.computeSha256("Java Developer\n5 years");
        String h2 = extractor.computeSha256("Java Developer\r\n5 years  ");
        String h3 = extractor.computeSha256("Python Developer\n5 years");

        assertEquals(64, h1.length());
        assertEquals(h1, h2);
        assertNotEquals(h1, h3);
    }

    @Test
    void normalizesSkillsAndPreservesSymbols() {
        assertEquals("react", extractor.normalizeSkill("React.js"));
        assertEquals("react", extractor.normalizeSkill("ReactJS"));
        assertEquals("nodejs", extractor.normalizeSkill("Node.js"));
        assertEquals("nodejs", extractor.normalizeSkill("Node.JS"));
        assertEquals("c++", extractor.normalizeSkill("C++"));
        assertEquals("c#", extractor.normalizeSkill("C#"));
        assertEquals("activemq", extractor.normalizeSkill("Active MQ"));
        assertEquals("rabbitmq", extractor.normalizeSkill("Rabbit MQ"));
        assertEquals("spring boot", extractor.normalizeSkill("Springboot"));
    }

    @Test
    void extractsExactDoubleExperience() {
        assertEquals(3.5, extractor.extractYearsOfExperience("Senior dev with 3.5+ years in Java"));
        assertEquals(2.9, extractor.extractYearsOfExperience("Experience: 2.9 yrs backend"));
        assertEquals(5.0, extractor.extractYearsOfExperience("2 years in Python, 5 years in Java"));
        assertEquals(0.0, extractor.extractYearsOfExperience("Fresh graduate, eager to learn"));
    }

    @Test
    void extractsMergedExperienceFromEmploymentDateRanges() {
        String resume = """
                eClinicalWorks · Jan 2022 – Mar 2024
                Restolabs · Oct 2020 – Dec 2021
                eZee Technosys · May 2019 – Dec 2019
                """;
        // 27 + 15 + 8 = 50 months = 4.2 years (no double counting)
        assertEquals(4.2, extractor.extractYearsOfExperience(resume));
    }
}
