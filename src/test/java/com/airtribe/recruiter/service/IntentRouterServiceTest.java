package com.airtribe.recruiter.service;

import com.airtribe.recruiter.service.IntentRouterService.UserIntent;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IntentRouterServiceTest {

    private final IntentRouterService router = new IntentRouterService();

    @Test
    void classifiesAllSixIntentsAccurately() {
        assertThat(router.classify("Find me candidates with React and 3+ years experience"))
                .isEqualTo(UserIntent.NEW_JD_SEARCH);
        assertThat(router.classify("Compare the top 3 matches side by side"))
                .isEqualTo(UserIntent.COMPARE_CANDIDATES);
        assertThat(router.classify("Why did John rank higher than Jane?"))
                .isEqualTo(UserIntent.EXPLAIN_RANKING);
        assertThat(router.classify("Actually, also require TypeScript as must-have"))
                .isEqualTo(UserIntent.REFINE_REQUIREMENTS);
        assertThat(router.classify("Generate interview questions for the borderline candidate"))
                .isEqualTo(UserIntent.GENERATE_QUESTIONS);
        assertThat(router.classify("exit"))
                .isEqualTo(UserIntent.END_SESSION);
    }
}
