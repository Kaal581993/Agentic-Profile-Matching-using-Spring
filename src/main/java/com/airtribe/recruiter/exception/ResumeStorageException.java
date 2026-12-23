package com.airtribe.recruiter.exception;

import org.springframework.http.HttpStatus;

public class ResumeStorageException extends AppException {

    public ResumeStorageException(String message, Throwable cause) {
        super(HttpStatus.INTERNAL_SERVER_ERROR, "RESUME_STORAGE_ERROR", message, cause);
    }
}
