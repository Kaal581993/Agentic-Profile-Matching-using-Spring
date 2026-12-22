package com.airtribe.recruiter.infrastructure.parser;

import com.airtribe.recruiter.domain.port.DocumentParserPort;
import com.airtribe.recruiter.domain.port.ParsedResume;
import com.airtribe.recruiter.domain.port.ResumeParsingException;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class TikaResumeParser implements DocumentParserPort {

    @Override
    public ParsedResume parse(Path safePath) {
        if (safePath == null || !Files.exists(safePath) || !Files.isRegularFile(safePath)) {
            throw new ResumeParsingException("Resume file does not exist or is not a regular file: " + safePath);
        }

        // Guard 1: Reject 0-byte files immediately before invoking Tika
        try {
            if (Files.size(safePath) == 0L) {
                throw new ResumeParsingException("Resume file is empty (0 bytes): " + safePath);
            }
        } catch (IOException e) {
            throw new ResumeParsingException("Failed to read file size for: " + safePath, e);
        }

        try {
            // 2. Delegate PDF / DOCX / TXT / MD extraction to Spring AI's TikaDocumentReader
            TikaDocumentReader reader = new TikaDocumentReader(new FileSystemResource(safePath));
            List<Document> documents = reader.get();

            if (documents == null || documents.isEmpty()) {
                throw new ResumeParsingException("No content extracted from resume: " + safePath);
            }

            // 3. Join extracted document chunks cleanly and trim
            String fullText = documents.stream()
                .map(Document::getText)
                .filter(text -> text != null && !text.isBlank())
                .collect(Collectors.joining("\n\n"))
                .trim();

            // Guard 2: Reject scanned/image-only PDFs or whitespace-only files
            if (fullText.isBlank()) {
                throw new ResumeParsingException("Extracted text is blank for resume: " + safePath);
            }

            // 4. Flatten Tika metadata values to Map<String, String>
            Map<String, String> metadata = new HashMap<>();
            Map<String, Object> firstMeta = documents.get(0).getMetadata();
            if (firstMeta != null) {
                firstMeta.forEach((k, v) -> {
                    if (v != null) {
                        metadata.put(k, String.valueOf(v));
                    }
                });
            }

            return new ParsedResume(safePath.toString(), fullText, metadata);

        } catch (ResumeParsingException e) {
            throw e;
        } catch (Exception e) {
            // Guard 3: Wrap any Tika/PDFBox/POI corruption errors in our domain exception
            throw new ResumeParsingException("Corrupt or unreadable resume file: " + safePath, e);
        }
    }
}
