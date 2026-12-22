package com.airtribe.recruiter.api.dto;

import com.airtribe.recruiter.domain.model.ComparisonResult;
import com.airtribe.recruiter.entities.MatchReport;
import com.airtribe.recruiter.service.IntentRouterService.UserIntent;
import jakarta.validation.constraints.NotBlank;

import java.util.List;

public final class ChatDtos {

    private ChatDtos() {
    }

    public record StartSessionRequest(
            @NotBlank(message = "jdText must not be blank")
            String jdText
    ) {
    }

    public record ChatMessageRequest(
            @NotBlank(message = "message must not be blank")
            String message,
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
