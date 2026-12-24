package com.airtribe.recruiter.agent.tools;

import com.airtribe.recruiter.domain.model.ComparisonResult;
import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.EvidenceCitation;
import com.airtribe.recruiter.entities.JobRequirements;
import com.airtribe.recruiter.entities.Recommendation;
import com.airtribe.recruiter.entities.Round;
import com.airtribe.recruiter.entities.ScoringWeights;
import com.airtribe.recruiter.infrastructure.security.PromptInjectionSanitizer;
import com.airtribe.recruiter.repository.InMemoryCandidateEvaluationRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.ParameterizedTypeReference;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RecruitmentToolsTest {

    private ChatClient.Builder mockBuilderReturning(ChatClient chatClient) {
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        when(builder.build()).thenReturn(chatClient);
        return builder;
    }

    @Test
    void extractRequirementsRejectsBlankOrShortJd() {
        ChatClient chatClient = mock(ChatClient.class, Answers.RETURNS_DEEP_STUBS);
        RecruitmentTools tools = new RecruitmentTools(
                mockBuilderReturning(chatClient),
                new InMemoryCandidateEvaluationRepository(),
                new PromptInjectionSanitizer()
        );

        assertThatThrownBy(() -> tools.extractRequirements(""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("too short");

        assertThatThrownBy(() -> tools.extractRequirements("Hire someone good"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("too short");
    }

    @Test
    void extractRequirementsCallsChatClientAndReturnsTypedRecord() {
        ChatClient chatClient = mock(ChatClient.class, Answers.RETURNS_DEEP_STUBS);
        RecruitmentTools.RawJobRequirements raw = new RecruitmentTools.RawJobRequirements(
                "Senior React Engineer",
                List.of("React", "TypeScript"),
                List.of("GraphQL"),
                3.0,
                null,
                List.of("SaaS"),
                new RecruitmentTools.RawScoringWeights(0.60, 0.25, 0.15)
        );
        JobRequirements expected = raw.toDomain();

        when(chatClient.prompt()
                .options(any())
                .system(any(String.class))
                .user(any(String.class))
                .call()
                .entity(RecruitmentTools.RawJobRequirements.class))
                .thenReturn(raw);

        RecruitmentTools tools = new RecruitmentTools(
                mockBuilderReturning(chatClient),
                new InMemoryCandidateEvaluationRepository(),
                new PromptInjectionSanitizer()
        );

        JobRequirements actual = tools.extractRequirements(
                "Looking for a Senior React Engineer with 3+ years React and TypeScript experience."
        );

        assertThat(actual).isEqualTo(expected);
    }

    @Test
    void extractRequirementsNormalizesUnnormalizedWeightsAndInvalidBounds() {
        ChatClient chatClient = mock(ChatClient.class, Answers.RETURNS_DEEP_STUBS);
        RecruitmentTools.RawJobRequirements raw = new RecruitmentTools.RawJobRequirements(
                "Backend Engineer",
                List.of("Java", "Spring Boot"),
                List.of("Docker"),
                -2.0,
                1.0,
                List.of(),
                new RecruitmentTools.RawScoringWeights(1.0, 1.0, 1.0)
        );

        when(chatClient.prompt()
                .options(any())
                .system(any(String.class))
                .user(any(String.class))
                .call()
                .entity(RecruitmentTools.RawJobRequirements.class))
                .thenReturn(raw);

        RecruitmentTools tools = new RecruitmentTools(
                mockBuilderReturning(chatClient),
                new InMemoryCandidateEvaluationRepository(),
                new PromptInjectionSanitizer()
        );

        JobRequirements actual = tools.extractRequirements(
                "Looking for a Backend Engineer skilled in Java, Spring Boot, and Docker."
        );

        double sum = actual.scoringWeights().mustHaveWeight()
                + actual.scoringWeights().niceToHaveWeight()
                + actual.scoringWeights().experienceWeight();
        assertThat(sum).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(actual.scoringWeights().mustHaveWeight()).isCloseTo(1.0 / 3.0, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(actual.minExperience()).isEqualTo(0.0);
        assertThat(actual.maxExperience()).isEqualTo(1.0);
    }

    @Test
    void rawJobRequirementsDeserializesUnnormalizedWeightsFromJson() {
        tools.jackson.databind.json.JsonMapper mapper = tools.jackson.databind.json.JsonMapper.builder().build();
        String llmJson = """
                {
                  "roleTitle": "Technical Support Engineer",
                  "mustHaveSkills": ["Linux", "SQL"],
                  "niceToHaveSkills": ["Docker"],
                  "minExperience": 2.0,
                  "maxExperience": null,
                  "domainConstraints": [],
                  "scoringWeights": {
                    "mustHaveWeight": 1.0,
                    "niceToHaveWeight": 1.0,
                    "experienceWeight": 1.0
                  }
                }
                """;

        RecruitmentTools.RawJobRequirements raw = mapper.readValue(llmJson, RecruitmentTools.RawJobRequirements.class);
        JobRequirements domain = raw.toDomain();

        assertThat(domain.roleTitle()).isEqualTo("Technical Support Engineer");
        assertThat(domain.scoringWeights().mustHaveWeight()
                + domain.scoringWeights().niceToHaveWeight()
                + domain.scoringWeights().experienceWeight())
                .isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-6));
    }

    @Test
    void compareCandidatesComputesExactDiffsAndFiltersVerifiedCitations() {
        InMemoryCandidateEvaluationRepository repo = new InMemoryCandidateEvaluationRepository();
        repo.save(new CandidateEvaluation(
                "john", "res-j", "John", 4.0, 1.0, 0.5, 0.845,
                Round.ROUND_3, Recommendation.HIRE,
                List.of("React expert"), List.of(), List.of(),
                List.of(
                        new EvidenceCitation("res-j", "john::0", "Experience", "john", "React 4 yrs", true),
                        new EvidenceCitation("res-j", "john::1", "Skills", "john", "Hallucinated skill", false)
                )
        ));
        repo.save(new CandidateEvaluation(
                "jane", "res-n", "Jane", 5.0, 0.75, 1.0, 0.835,
                Round.ROUND_3, Recommendation.BORDERLINE,
                List.of("Strong bonus skills"), List.of("Missing 1 must-have"), List.of("Add project proof"),
                List.of(new EvidenceCitation("res-n", "jane::0", "Experience", "jane", "Vue and Next.js", true))
        ));

        RecruitmentTools tools = new RecruitmentTools(
                mockBuilderReturning(mock(ChatClient.class, Answers.RETURNS_DEEP_STUBS)),
                repo,
                new PromptInjectionSanitizer()
        );

        ComparisonResult result = tools.compareCandidates(List.of("john", "jane"));

        assertThat(result.success()).isTrue();
        assertThat(result.candidates()).hasSize(2);
        assertThat(result.candidates().get(0).verifiedCitations()).hasSize(1);
        assertThat(result.pairwiseDiffs()).hasSize(1);

        ComparisonResult.PairwiseDiff diff = result.pairwiseDiffs().get(0);
        assertThat(diff.mustHaveDiff()).isEqualTo(0.25);
        assertThat(diff.niceToHaveDiff()).isEqualTo(-0.5);
        assertThat(diff.experienceDiff()).isEqualTo(-1.0);
        assertThat(diff.weightedScoreDiff()).isEqualTo(0.01);
    }

    @Test
    void compareCandidatesAndQuestionsHandleUnknownIdsGracefully() {
        RecruitmentTools tools = new RecruitmentTools(
                mockBuilderReturning(mock(ChatClient.class, Answers.RETURNS_DEEP_STUBS)),
                new InMemoryCandidateEvaluationRepository(),
                new PromptInjectionSanitizer()
        );

        ComparisonResult tooFew = tools.compareCandidates(List.of("only-one"));
        assertThat(tooFew.success()).isFalse();

        ComparisonResult missing = tools.compareCandidates(List.of("missing-1", "missing-2"));
        assertThat(missing.success()).isFalse();
        assertThat(missing.message()).contains("missing-1", "missing-2");

        List<String> questions = tools.generateInterviewQuestions("non-existent");
        assertThat(questions).hasSize(1);
        assertThat(questions.get(0)).startsWith("ERROR:");
    }

    @Test
    @SuppressWarnings("unchecked")
    void generateInterviewQuestionsReturnsTargetedQuestions() {
        InMemoryCandidateEvaluationRepository repo = new InMemoryCandidateEvaluationRepository();
        repo.save(new CandidateEvaluation(
                "cand-b", "res-b", "Borderline Candidate", 3.0, 0.65, 0.5, 0.65,
                Round.ROUND_3, Recommendation.BORDERLINE,
                List.of("Good React fundamentals"),
                List.of("No TypeScript generics mentioned"),
                List.of("Build a typed design system"),
                List.of()
        ));

        ChatClient chatClient = mock(ChatClient.class, Answers.RETURNS_DEEP_STUBS);
        List<String> expectedQuestions = List.of("Q1", "Q2", "Q3", "Q4", "Q5");
        when(chatClient.prompt()
                .options(any())
                .system(any(String.class))
                .user(any(String.class))
                .call()
                .entity(any(ParameterizedTypeReference.class)))
                .thenReturn(expectedQuestions);

        RecruitmentTools tools = new RecruitmentTools(
                mockBuilderReturning(chatClient),
                repo,
                new PromptInjectionSanitizer()
        );

        List<String> questions = tools.generateInterviewQuestions("cand-b");

        assertThat(questions).containsExactly("Q1", "Q2", "Q3", "Q4", "Q5");
    }
}
