package com.airtribe.recruiter.domain.port;

import java.nio.file.Path;

public interface DocumentParserPort {
    ParsedResume parse(Path safePath);
}
