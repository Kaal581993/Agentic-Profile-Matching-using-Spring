package com.airtribe.recruiter.service;

import com.airtribe.recruiter.service.IntentRouterService.UserIntent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class IntentRouterServiceTest {

    private IntentRouterService router;

    @BeforeEach
    void setUp() {
        router = new IntentRouterService();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n"})
    void classify_nullOrBlank_defaultsToNewJdSearch(String input) {
        // Arrange / Act
        UserIntent intent = router.classify(input);

        // Assert
        assertThat(intent).isEqualTo(UserIntent.NEW_JD_SEARCH);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "exit",
            "QUIT",
            "bye thanks",
            "done for now",
            "stop",
            "end session please"
    })
    void classify_endSessionKeywords_returnsEndSession(String input) {
        // Arrange / Act
        UserIntent intent = router.classify(input);

        // Assert
        assertThat(intent).isEqualTo(UserIntent.END_SESSION);
    }

    @Test
    void classify_endKeywordMidSentence_doesNotEndSession() {
        // Arrange
        String message = "Looking for a React lead who won't quit on tough migrations";

        // Act
        UserIntent intent = router.classify(message);

        // Assert
        assertThat(intent).isEqualTo(UserIntent.NEW_JD_SEARCH);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Generate interview questions for the borderline candidate",
            "Give me screening questions for Jane",
            "Suggest questions for john-patel"
    })
    void classify_questionKeywords_returnsGenerateQuestions(String input) {
        // Arrange / Act
        UserIntent intent = router.classify(input);

        // Assert
        assertThat(intent).isEqualTo(UserIntent.GENERATE_QUESTIONS);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Compare the top 3 matches side by side",
            "Show John and Jane side by side",
            "Head to head comparison of top two"
    })
    void classify_compareKeywords_returnsCompareCandidates(String input) {
        // Arrange / Act
        UserIntent intent = router.classify(input);

        // Assert
        assertThat(intent).isEqualTo(UserIntent.COMPARE_CANDIDATES);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Why did John rank higher than Jane?",
            "Who ranked higher after iteration 2?",
            "Why is Sarah above Marcus?",
            "Explain ranking differences",
            "Show rank change summary",
            "What changed?"
    })
    void classify_explainRankingKeywords_returnsExplainRanking(String input) {
        // Arrange / Act
        UserIntent intent = router.classify(input);

        // Assert
        assertThat(intent).isEqualTo(UserIntent.EXPLAIN_RANKING);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Actually, also require TypeScript as must-have",
            "Also require AWS",
            "Make GraphQL a must have skill",
            "Change minimum experience to 5 years",
            "Bump weight for must-have skills",
            "Reduce min years to 2",
            "Increase focus on Spring Boot"
    })
    void classify_refinementKeywords_returnsRefineRequirements(String input) {
        // Arrange / Act
        UserIntent intent = router.classify(input);

        // Assert
        assertThat(intent).isEqualTo(UserIntent.REFINE_REQUIREMENTS);
    }

    @Test
    void classify_precedence_questionsBeatCompare() {
        // Arrange
        String message = "Generate interview questions to compare John and Jane";

        // Act
        UserIntent intent = router.classify(message);

        // Assert
        assertThat(intent).isEqualTo(UserIntent.GENERATE_QUESTIONS);
    }
}
