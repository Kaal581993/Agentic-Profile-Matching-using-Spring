package com.airtribe.recruiter.exception;

import org.springframework.http.HttpStatus;

public class SecurityViolationException extends AppException {

    public SecurityViolationException(String message) {
        super(HttpStatus.FORBIDDEN, "SECURITY_VIOLATION", message);
    }

    public SecurityViolationException(String message, Throwable cause) {
        super(HttpStatus.FORBIDDEN, "SECURITY_VIOLATION", message, cause);
    }
}
