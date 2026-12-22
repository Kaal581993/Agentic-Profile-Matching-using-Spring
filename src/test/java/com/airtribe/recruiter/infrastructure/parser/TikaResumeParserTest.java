package com.airtribe.recruiter.infrastructure.parser;

import com.airtribe.recruiter.domain.port.ParsedResume;
import com.airtribe.recruiter.domain.port.ResumeParsingException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class TikaResumeParserTest {

    @TempDir
    Path tempDir;

    private final TikaResumeParser parser = new TikaResumeParser();

    @Test
    void parsesValidTextFile() throws Exception {
        Path txt = tempDir.resolve("alice.txt");
        Files.writeString(txt, "Alice Dev\nJava, Spring Boot, Kafka\n5 years experience.");

        ParsedResume result = parser.parse(txt);

        assertNotNull(result.fullText());
        assertTrue(result.fullText().contains("Spring Boot"));
        assertEquals(txt.toString(), result.sourcePath());
    }

    @Test
    void rejectsEmptyAndBlankFiles() throws Exception {
        Path empty = tempDir.resolve("empty.txt");
        Files.createFile(empty);
        assertThrows(ResumeParsingException.class, () -> parser.parse(empty));

        Path blank = tempDir.resolve("blank.md");
        Files.writeString(blank, "   \n\t  ");
        assertThrows(ResumeParsingException.class, () -> parser.parse(blank));
    }

    @Test
    void rejectsCorruptPdf() throws Exception {
        Path corruptPdf = tempDir.resolve("broken.pdf");
        Files.write(corruptPdf, new byte[]{0x01, 0x02, 0x03, 0x04});
        assertThrows(ResumeParsingException.class, () -> parser.parse(corruptPdf));
    }
}
