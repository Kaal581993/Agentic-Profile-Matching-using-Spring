package com.airtribe.recruiter.api;

import com.airtribe.recruiter.api.dto.ChatDtos.ChatMessageRequest;
import com.airtribe.recruiter.api.dto.ChatDtos.ChatTurnResponse;
import com.airtribe.recruiter.api.dto.ChatDtos.StartSessionRequest;
import com.airtribe.recruiter.entities.MatchReport;
import com.airtribe.recruiter.service.ChatSessionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;

@Validated
@RestController
@RequestMapping("/api/sessions")
public class ChatController {

    private final ChatSessionService chatSessionService;

    public ChatController(ChatSessionService chatSessionService) {
        this.chatSessionService = chatSessionService;
    }

    @PostMapping
    public ChatTurnResponse startSession(@Valid @RequestBody StartSessionRequest request) {
        return chatSessionService.startSession(request.jdText());
    }

    @PostMapping("/{sessionId}/message")
    public ChatTurnResponse sendMessage(
            @PathVariable @NotBlank(message = "sessionId must not be blank") String sessionId,
            @Valid @RequestBody ChatMessageRequest request
    ) {
        return chatSessionService.handleMessage(sessionId, request.message(), request.candidateIds());
    }

    @GetMapping("/{sessionId}/report")
    public MatchReport getReport(
            @PathVariable @NotBlank(message = "sessionId must not be blank") String sessionId
    ) {
        return chatSessionService.getReport(sessionId);
    }

    @GetMapping(value = "/{sessionId}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamMessage(
            @PathVariable @NotBlank(message = "sessionId must not be blank") String sessionId,
            @RequestParam @NotBlank(message = "message must not be blank") @Size(max = 5_000, message = "message must be at most 5,000 characters") String message
    ) {
        SseEmitter emitter = new SseEmitter(120_000L);
        CompletableFuture.runAsync(() -> {
            try {
                emitter.send(SseEmitter.event().name("status").data("Processing turn..."));
                ChatTurnResponse response = chatSessionService.handleMessage(sessionId, message, List.of());
                emitter.send(SseEmitter.event().name("result").data(response));
                emitter.complete();
            } catch (IOException | RuntimeException ex) {
                emitter.completeWithError(ex);
            }
        });
        return emitter;
    }
}
