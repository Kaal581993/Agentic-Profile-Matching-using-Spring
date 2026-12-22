package com.airtribe.recruiter.agent.verification;

import com.airtribe.recruiter.domain.model.ResumeChunk;
import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.EvidenceCitation;
import com.airtribe.recruiter.entities.Recommendation;
import com.airtribe.recruiter.entities.Round;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroundingVerifierServiceTest {

    private final GroundingVerifierService verifier = new GroundingVerifierService();

    @Test
    void catchesHallucinatedQuoteAndOverridesTamperedScore() {
        List<ResumeChunk> chunks = List.of(
                new ResumeChunk("cand-1", "cand-1::0", "Experience",
                        "Built Java 21 microservices\nwith Kafka and Postgres.", 5.0, List.of("java", "kafka"))
        );

        // First quote is real (different casing/whitespace); second is hallucinated; LLM lied verified=true on both
        // True score = 0.5*0.8 + 0.2*0.5 + 0.3*1.0 = 0.80, LLM tampered it to 0.99
        CandidateEvaluation llmOutput = new CandidateEvaluation(
                "cand-1",
                "res-1",
                "Alice Dev",
                5.0,
                0.8,
                0.5,
                0.99,
                Round.ROUND_2,
                Recommendation.HIRE,
                List.of("Java 21 microservices"),
                List.of(),
                List.of(),
                List.of(
                        new EvidenceCitation("res-1", "cand-1::0", "Experience", "cand-1",
                                "built java 21 microservices with kafka", true),
                        new EvidenceCitation("res-1", "cand-1::0", "Experience", "cand-1",
                                "Led a 50-person Rust kernel team", true)
                )
        );

        VerificationResult result = verifier.verify(llmOutput, chunks, 0.5, 0.2, 0.3, 1.0);

        assertFalse(result.allCitationsVerified());
        assertFalse(result.scoreMathValid());
        assertEquals(2, result.issues().size());

        // Real quote stays true; hallucinated quote flipped to false
        assertTrue(result.verifiedEvaluation().citations().get(0).verified());
        assertFalse(result.verifiedEvaluation().citations().get(1).verified());

        // Tampered 0.99 overridden with deterministic 0.80
        assertEquals(0.80, result.verifiedEvaluation().weightedScore(), 1e-6);
    }

    @Test
    void passesWhenAllCitationsMatchAndScoreMathMatches() {
        List<ResumeChunk> chunks = List.of(
                new ResumeChunk("cand-2", "cand-2::0", "Skills",
                        "React, TypeScript, and Node.js production apps", 4.0, List.of("react", "typescript"))
        );

        CandidateEvaluation valid = new CandidateEvaluation(
                "cand-2",
                "res-2",
                "Bob Dev",
                4.0,
                1.0,
                0.5,
                0.85,
                Round.ROUND_3,
                Recommendation.HIRE,
                List.of("Strong React"),
                List.of(),
                List.of(),
                List.of(
                        new EvidenceCitation("res-2", "cand-2::0", "Skills", "cand-2",
                                "React, TypeScript, and Node.js", false)
                )
        );

        // 0.6*1.0 + 0.2*0.5 + 0.2*0.75 = 0.85
        VerificationResult result = verifier.verify(valid, chunks, 0.6, 0.2, 0.2, 0.75);

        assertTrue(result.allCitationsVerified());
        assertTrue(result.scoreMathValid());
        assertTrue(result.issues().isEmpty());
        assertTrue(result.verifiedEvaluation().citations().get(0).verified());
        assertEquals(0.85, result.verifiedEvaluation().weightedScore(), 1e-6);
    }
}
