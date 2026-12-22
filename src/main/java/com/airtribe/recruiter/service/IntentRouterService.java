package com.airtribe.recruiter.service;

import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
public class IntentRouterService {

    public enum UserIntent {
        NEW_JD_SEARCH,
        REFINE_REQUIREMENTS,
        COMPARE_CANDIDATES,
        EXPLAIN_RANKING,
        GENERATE_QUESTIONS,
        END_SESSION
    }

    public UserIntent classify(String message) {
        if (message == null || message.isBlank()) {
            return UserIntent.NEW_JD_SEARCH;
        }
        String lower = message.trim().toLowerCase(Locale.ROOT);

        if (lower.matches("^(exit|quit|bye|done|stop|end session)\\b.*")) {
            return UserIntent.END_SESSION;
        }
        if (lower.contains("interview question")
                || lower.contains("screening question")
                || lower.contains("questions for")) {
            return UserIntent.GENERATE_QUESTIONS;
        }
        if (lower.contains("compare")
                || lower.contains("side by side")
                || lower.contains("head to head")) {
            return UserIntent.COMPARE_CANDIDATES;
        }
        if (lower.contains("why did")
                || lower.contains("rank higher")
                || lower.contains("ranked higher")
                || lower.contains("why is")
                || lower.contains("explain ranking")
                || lower.contains("rank change")
                || lower.contains("what changed")) {
            return UserIntent.EXPLAIN_RANKING;
        }
        if (lower.contains("actually")
                || lower.contains("also require")
                || lower.contains("make ")
                || lower.contains("change ")
                || lower.contains("update ")
                || lower.contains("bump ")
                || lower.contains("reduce ")
                || lower.contains("increase ")
                || lower.contains("require ")
                || lower.contains("must-have")
                || lower.contains("must have")
                || lower.contains("nice-to-have")
                || lower.contains("nice to have")
                || lower.contains("minimum experience")) {
            return UserIntent.REFINE_REQUIREMENTS;
        }

        return UserIntent.NEW_JD_SEARCH;
    }
}
