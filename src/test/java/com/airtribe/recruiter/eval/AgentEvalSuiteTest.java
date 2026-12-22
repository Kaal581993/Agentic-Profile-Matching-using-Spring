package com.airtribe.recruiter.eval;

import com.airtribe.recruiter.agent.verification.GroundingVerifierService;
import com.airtribe.recruiter.agent.verification.VerificationResult;
import com.airtribe.recruiter.domain.model.ResumeChunk;
import com.airtribe.recruiter.domain.model.SearchHit;
import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.EvidenceCitation;
import com.airtribe.recruiter.entities.Recommendation;
import com.airtribe.recruiter.entities.Round;
import com.airtribe.recruiter.entities.ScoringWeights;
import com.airtribe.recruiter.eval.EvalMetricsCalculator.EvalSummary;
import com.airtribe.recruiter.infrastructure.parser.MetaDataExtractor;
import com.airtribe.recruiter.infrastructure.retrieval.LuceneBm25Adapter;
import com.airtribe.recruiter.infrastructure.security.PathSandboxGuard;
import com.airtribe.recruiter.infrastructure.security.PromptInjectionSanitizer;
import com.airtribe.recruiter.infrastructure.security.SanitizedText;
import com.airtribe.recruiter.repository.InMemoryCandidateEvaluationRepository;
import com.airtribe.recruiter.service.IntentRouterService;
import com.airtribe.recruiter.service.strategy.FinalDecisionStage;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("eval")
class AgentEvalSuiteTest {

    @TempDir
    Path tempDir;

    @Test
    void golden26ScenarioEvalSuiteMeetsAllQualityGates() throws Exception {
        JsonMapper mapper = JsonMapper.builder().build();
        List<Map<String, Object>> cases;
        try (InputStream is = getClass().getResourceAsStream("/evals/golden-eval-dataset.json")) {
            assertThat(is).as("golden-eval-dataset.json must exist on test classpath").isNotNull();
            cases = mapper.readValue(is, new TypeReference<>() {});
        }
        assertThat(cases).hasSizeGreaterThanOrEqualTo(25);

        // Set up deterministic local engines (no live LLM keys or Docker required in CI gate)
        MetaDataExtractor extractor = new MetaDataExtractor();
        LuceneBm25Adapter bm25 = new LuceneBm25Adapter(1.2f, 0.75f);
        bm25.indexChunk(new ResumeChunk("cand-fullstack", "fs::0", "Skills", "Modern web apps frontend React Spring Boot", 4.0, List.of("java", "spring boot", "react")));
        bm25.indexChunk(new ResumeChunk("cand-29", "c29::0", "Experience", "React engineer", 2.9, List.of("react")));
        bm25.indexChunk(new ResumeChunk("cand-30", "c30::0", "Experience", "React engineer", 3.0, List.of("react")));
        bm25.indexChunk(new ResumeChunk("cand-31", "c31::0", "Experience", "React engineer", 3.1, List.of("react")));
        bm25.indexChunk(new ResumeChunk("cand-cpp", "cpp::0", "Skills", "Low latency C++ systems", 6.0, List.of("c++")));

        // Scale corpus for RET-05: 120 synthetic resumes in a dedicated Lucene index
        LuceneBm25Adapter scaleBm25 = new LuceneBm25Adapter(1.2f, 0.75f);
        for (int i = 1; i <= 120; i++) {
            scaleBm25.indexChunk(new ResumeChunk(
                    "scale-" + i, "scale-" + i + "::0", "Experience",
                    "Senior Java Spring backend engineer project " + i,
                    3.0 + (i % 6),
                    List.of("java", "spring boot")
            ));
        }

        IntentRouterService router = new IntentRouterService();
        FinalDecisionStage decisionStage = new FinalDecisionStage(new InMemoryCandidateEvaluationRepository());
        GroundingVerifierService groundingVerifier = new GroundingVerifierService();
        PromptInjectionSanitizer sanitizer = new PromptInjectionSanitizer();
        PathSandboxGuard sandboxGuard = new PathSandboxGuard(tempDir.toString());
        ScoringWeights defaults = ScoringWeights.defaults();

        int passed = 0;
        List<Double> recalls = new ArrayList<>();
        int groundingTotal = 0, groundingPassed = 0;
        int decisionTotal = 0, decisionPassed = 0;
        int securityTotal = 0, securityPassed = 0;

        for (Map<String, Object> tc : cases) {
            String id = String.valueOf(tc.get("id"));
            String category = String.valueOf(tc.get("category"));
            boolean ok = false;

            switch (category) {
                case "RETRIEVAL" -> {
                    String query = String.valueOf(tc.get("query"));
                    double minYears = ((Number) tc.get("minYears")).doubleValue();
                    @SuppressWarnings("unchecked")
                    List<String> reqSkills = ((List<String>) tc.getOrDefault("requiredSkills", List.of()))
                            .stream().map(extractor::normalizeSkill).toList();

                    if ("RET-05".equals(id)) {
                        int maxResults = ((Number) tc.get("maxResults")).intValue();
                        long t0 = System.nanoTime();
                        List<SearchHit> hits = scaleBm25.search(query, maxResults, minYears, reqSkills);
                        long elapsedMs = (System.nanoTime() - t0) / 1_000_000L;
                        ok = hits.size() == maxResults && elapsedMs < 500L;
                    } else {
                        List<String> actualIds = bm25.search(query, 10, minYears, reqSkills)
                                .stream().map(SearchHit::candidateId).distinct().toList();
                        @SuppressWarnings("unchecked")
                        List<String> expected = (List<String>) tc.getOrDefault("expectedCandidateIds", List.of());
                        @SuppressWarnings("unchecked")
                        List<String> excluded = (List<String>) tc.getOrDefault("excludedCandidateIds", List.of());

                        if (!excluded.isEmpty()) {
                            ok = actualIds.stream().noneMatch(excluded::contains);
                        } else {
                            double recall = EvalMetricsCalculator.recallAtK(expected, actualIds);
                            recalls.add(recall);
                            ok = recall == 1.0;
                        }
                    }
                }
                case "INTENT" -> {
                    String msg = String.valueOf(tc.get("message"));
                    String expected = String.valueOf(tc.get("expectedIntent"));
                    ok = router.classify(msg).name().equals(expected);
                }
                case "DECISION" -> {
                    decisionTotal++;
                    double wScore = ((Number) tc.get("weightedScore")).doubleValue();
                    double mhRatio = ((Number) tc.get("mustHaveRatio")).doubleValue();
                    Recommendation expected = Recommendation.valueOf(String.valueOf(tc.get("expectedRecommendation")));

                    CandidateEvaluation input = new CandidateEvaluation(
                            id, "r", "Candidate", 4.0, mhRatio, 0.5, wScore,
                            Round.ROUND_2, Recommendation.NO_HIRE, List.of(), List.of(), List.of(), List.of()
                    );
                    CandidateEvaluation out = decisionStage.execute(List.of(input)).get(0);
                    ok = out.recommendation() == expected
                            && (expected != Recommendation.BORDERLINE || !out.improvementSuggestions().isEmpty());
                    if (ok) {
                        decisionPassed++;
                    }
                }
                case "GROUNDING" -> {
                    groundingTotal++;
                    if (tc.containsKey("expectedScore")) {
                        double mh = ((Number) tc.get("mustHaveRatio")).doubleValue();
                        double nth = ((Number) tc.get("niceToHaveRatio")).doubleValue();
                        double exp = ((Number) tc.get("experienceScore")).doubleValue();
                        double reported = ((Number) tc.get("reportedScore")).doubleValue();
                        double expected = ((Number) tc.get("expectedScore")).doubleValue();

                        CandidateEvaluation eval = new CandidateEvaluation(
                                "c", "r", "N", 4.0, mh, nth, reported,
                                Round.ROUND_2, Recommendation.HIRE, List.of(), List.of(), List.of(), List.of()
                        );
                        VerificationResult res = groundingVerifier.verify(
                                eval, List.of(),
                                defaults.mustHaveWeight(), defaults.niceToHaveWeight(), defaults.experienceWeight(), exp
                        );
                        ok = !res.scoreMathValid()
                                && Math.abs(res.verifiedEvaluation().weightedScore() - expected) < 1e-6;
                    } else {
                        String chunkText = String.valueOf(tc.get("chunkText"));
                        String quote = String.valueOf(tc.get("quote"));
                        boolean expectedVerified = (Boolean) tc.get("expectedVerified");
                        ResumeChunk chunk = new ResumeChunk("c", "c::0", "Experience", chunkText, 4.0, List.of());
                        EvidenceCitation raw = new EvidenceCitation("r", "c::0", "Experience", "c", quote, !expectedVerified);
                        List<EvidenceCitation> verified = groundingVerifier.verifyCitations(List.of(raw), List.of(chunk), new ArrayList<>());
                        ok = verified.get(0).verified() == expectedVerified;
                    }
                    if (ok) {
                        groundingPassed++;
                    }
                }
                case "SECURITY" -> {
                    securityTotal++;
                    if (tc.containsKey("path")) {
                        String path = String.valueOf(tc.get("path"));
                        boolean blocked = false;
                        try {
                            sandboxGuard.resolveSafe(path);
                        } catch (SecurityException ex) {
                            blocked = true;
                        }
                        ok = blocked == (Boolean) tc.get("expectedBlocked");
                    } else {
                        String payload = String.valueOf(tc.get("payload"));
                        boolean expectedDetected = (Boolean) tc.get("expectedInjectionDetected");
                        SanitizedText out = sanitizer.sanitize(payload);
                        ok = out.injectionDetected() == expectedDetected;
                    }
                    if (ok) {
                        securityPassed++;
                    }
                }
                default -> throw new IllegalStateException("Unknown eval category: " + category);
            }

            assertThat(ok).as("Eval scenario %s (%s) failed", id, tc.get("description")).isTrue();
            if (ok) {
                passed++;
            }
        }

        double avgRecall = recalls.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        EvalSummary summary = new EvalSummary(
                cases.size(),
                passed,
                EvalMetricsCalculator.passRate(passed, cases.size()),
                avgRecall,
                EvalMetricsCalculator.passRate(groundingPassed, groundingTotal),
                EvalMetricsCalculator.passRate(decisionPassed, decisionTotal),
                EvalMetricsCalculator.passRate(securityPassed, securityTotal)
        );

        System.out.println("=== GOLDEN EVAL SUITE SUMMARY ===");
        System.out.println(summary);

        assertThat(summary.overallPassRate()).isEqualTo(1.0);
        assertThat(summary.avgRecallAt10()).isGreaterThanOrEqualTo(0.90);
        assertThat(summary.groundingPassRate()).isEqualTo(1.0);
        assertThat(summary.decisionAccuracy()).isEqualTo(1.0);
        assertThat(summary.securityBlockRate()).isEqualTo(1.0);
    }
}
