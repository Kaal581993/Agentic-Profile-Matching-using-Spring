package com.airtribe.recruiter.api.dto;

import com.airtribe.recruiter.domain.model.ComparisonResult;
import com.airtribe.recruiter.entities.MatchReport;
import com.airtribe.recruiter.service.IntentRouterService.UserIntent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class ChatDtos {

    private ChatDtos() {
    }

    public record StartSessionRequest(
            @NotBlank(message = "jdText must not be blank")
            @Size(min = 10, max = 20_000, message = "jdText must be between 10 and 20,000 characters")
            String jdText
    ) {
    }

    public record ChatMessageRequest(
            @NotBlank(message = "message must not be blank")
            @Size(max = 5_000, message = "message must be at most 5,000 characters")
            String message,
            @Size(max = 10, message = "candidateIds must contain at most 10 entries")
            List<String> candidateIds
    ) {
        public ChatMessageRequest {
            candidateIds = candidateIds == null ? List.of() : List.copyOf(candidateIds);
        }
    }

    public record ChatTurnResponse(
            String sessionId,
            UserIntent intent,
            String reply,
            MatchReport report,
            ComparisonResult comparison,
            List<String> interviewQuestions,
            int iterationCount
    ) {
        public ChatTurnResponse {
            interviewQuestions = interviewQuestions == null ? List.of() : List.copyOf(interviewQuestions);
        }
    }
}
