package com.airtribe.recruiter.api;

import com.airtribe.recruiter.api.dto.ChatDtos.ChatMessageRequest;
import com.airtribe.recruiter.api.dto.ChatDtos.StartSessionRequest;
import com.airtribe.recruiter.api.dto.ResumeDtos.TextResumeRequest;
import com.airtribe.recruiter.domain.port.ResumeParsingException;
import com.airtribe.recruiter.exception.InvalidRequestException;
import com.airtribe.recruiter.exception.ResourceNotFoundException;
import com.airtribe.recruiter.exception.SecurityViolationException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler handler;
    private MockHttpServletRequest request;
    private Validator validator;

    @BeforeEach
    void setUp() {
        handler = new GlobalExceptionHandler();
        request = new MockHttpServletRequest("POST", "/api/resumes/upload");
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void handlesAppExceptionsWithCustomStatusAndErrorCode() {
        ProblemDetail bad = handler.handleAppException(new InvalidRequestException("Empty file list"), request);
        assertThat(bad.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(bad.getProperties()).containsEntry("errorCode", "INVALID_REQUEST");
        assertThat(bad.getProperties()).containsEntry("path", "/api/resumes/upload");
        assertThat(bad.getProperties()).containsKey("timestamp");

        ProblemDetail notFound = handler.handleAppException(new ResourceNotFoundException("Session missing"), request);
        assertThat(notFound.getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
        assertThat(notFound.getProperties()).containsEntry("errorCode", "RESOURCE_NOT_FOUND");

        ProblemDetail forbidden = handler.handleAppException(new SecurityViolationException("Path escape"), request);
        assertThat(forbidden.getStatus()).isEqualTo(HttpStatus.FORBIDDEN.value());
        assertThat(forbidden.getProperties()).containsEntry("errorCode", "SECURITY_VIOLATION");
    }

    @Test
    @SuppressWarnings("unchecked")
    void handlesMethodArgumentNotValidWithFieldErrors() throws Exception {
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new Object(), "startSessionRequest");
        binding.addError(new FieldError("startSessionRequest", "jdText", "jdText must not be blank"));
        MethodParameter param = new MethodParameter(
                ChatController.class.getDeclaredMethod("startSession", StartSessionRequest.class), 0
        );
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(param, binding);

        ProblemDetail problem = handler.handleValidation(ex, request);

        assertThat(problem.getStatus()).isEqualTo(400);
        assertThat(problem.getProperties()).containsEntry("errorCode", "VALIDATION_FAILED");
        Map<String, String> fieldErrors = (Map<String, String>) problem.getProperties().get("fieldErrors");
        assertThat(fieldErrors).containsEntry("jdText", "jdText must not be blank");
    }

    @Test
    @SuppressWarnings("unchecked")
    void handlesConstraintViolationException() {
        Set<ConstraintViolation<TextResumeRequest>> violations =
                validator.validate(new TextResumeRequest("A", "too short"));
        ConstraintViolationException ex = new ConstraintViolationException(violations);

        ProblemDetail problem = handler.handleConstraintViolation(ex, request);

        assertThat(problem.getStatus()).isEqualTo(400);
        assertThat(problem.getProperties()).containsEntry("errorCode", "CONSTRAINT_VIOLATION");
        Map<String, String> fieldErrors = (Map<String, String>) problem.getProperties().get("fieldErrors");
        assertThat(fieldErrors).containsKeys("name", "content");
    }

    @Test
    void handlesMalformedJsonTypeMismatchAndMissingInputs() {
        var jsonEx = new HttpMessageNotReadableException(
                "Bad JSON", new MockHttpInputMessage("{".getBytes(StandardCharsets.UTF_8))
        );
        assertThat(handler.handleMalformedJson(jsonEx, request).getProperties())
                .containsEntry("errorCode", "MALFORMED_JSON");

        var mismatchEx = new MethodArgumentTypeMismatchException("INVALID", Enum.class, "eventType", null, null);
        assertThat(handler.handleTypeMismatch(mismatchEx, request).getDetail())
                .contains("eventType").contains("INVALID");

        var missingParam = new MissingServletRequestParameterException("message", "String");
        assertThat(handler.handleMissingParam(missingParam, request).getProperties())
                .containsEntry("errorCode", "MISSING_PARAMETER");

        var missingPart = new MissingServletRequestPartException("files");
        assertThat(handler.handleMissingPart(missingPart, request).getProperties())
                .containsEntry("errorCode", "MISSING_MULTIPART_FILE");
    }

    @Test
    void handlesUploadLimitsUnsupportedMediaUnprocessableAndResponseStatus() {
        ProblemDetail tooLarge = handler.handlePayloadTooLarge(new MaxUploadSizeExceededException(10_000_000L), request);
        assertThat(tooLarge.getStatus()).isEqualTo(413);
        assertThat(tooLarge.getProperties()).containsEntry("errorCode", "PAYLOAD_TOO_LARGE");

        var mediaEx = new HttpMediaTypeNotSupportedException(MediaType.TEXT_PLAIN, List.of(MediaType.APPLICATION_JSON));
        ProblemDetail unsupported = handler.handleUnsupportedMediaType(mediaEx, request);
        assertThat(unsupported.getStatus()).isEqualTo(415);

        ProblemDetail unprocessable = handler.handleResumeParsing(new ResumeParsingException("Corrupt PDF"), request);
        assertThat(unprocessable.getStatus()).isEqualTo(422);
        assertThat(unprocessable.getProperties()).containsEntry("errorCode", "RESUME_PARSING_FAILED");

        ProblemDetail conflict = handler.handleResponseStatus(
                new ResponseStatusException(HttpStatus.CONFLICT, "Duplicate session"), request
        );
        assertThat(conflict.getStatus()).isEqualTo(409);
    }

    @Test
    void handlesUnexpectedExceptionWithoutLeakingInternalDetails() {
        ProblemDetail problem = handler.handleUnexpected(
                new RuntimeException("jdbc:postgresql://secret-host/db password mismatch"), request
        );

        assertThat(problem.getStatus()).isEqualTo(500);
        assertThat(problem.getDetail()).doesNotContain("secret-host").doesNotContain("password");
        assertThat(problem.getProperties()).containsEntry("errorCode", "INTERNAL_SERVER_ERROR");
    }

    @Test
    void dtoBeanValidationsRejectInvalidRequests() {
        assertThat(validator.validate(new StartSessionRequest("short"))).isNotEmpty();
        assertThat(validator.validate(new StartSessionRequest("Senior Java Engineer with 5+ years Spring Boot")))
                .isEmpty();

        assertThat(validator.validate(new ChatMessageRequest(" ", List.of()))).isNotEmpty();
        assertThat(validator.validate(new ChatMessageRequest(
                "Compare", List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11")
        ))).isNotEmpty();

        assertThat(validator.validate(new TextResumeRequest("Priya Sharma", "too short"))).isNotEmpty();
        assertThat(validator.validate(new TextResumeRequest(
                "Priya Sharma", "5 years building React, TypeScript, and GraphQL web apps"
        ))).isEmpty();
    }
}
