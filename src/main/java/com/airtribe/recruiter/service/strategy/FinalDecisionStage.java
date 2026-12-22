package com.airtribe.recruiter.service.strategy;

import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.Recommendation;
import com.airtribe.recruiter.entities.Round;
import com.airtribe.recruiter.repository.CandidateEvaluationRepository;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class FinalDecisionStage
        implements ScreeningRoundStrategy<List<CandidateEvaluation>, List<CandidateEvaluation>> {

    private static final double HIRE_WEIGHTED_THRESHOLD = 0.78;
    private static final double HIRE_MUST_HAVE_THRESHOLD = 0.80;
    private static final double BORDERLINE_WEIGHTED_THRESHOLD = 0.55;

    private final CandidateEvaluationRepository evaluationRepository;

    public FinalDecisionStage(CandidateEvaluationRepository evaluationRepository) {
        this.evaluationRepository = evaluationRepository;
    }

    @Override
    public String roundName() {
        return "round_3_final_decision";
    }

    @Override
    public List<CandidateEvaluation> execute(List<CandidateEvaluation> evaluations) {
        if (evaluations == null || evaluations.isEmpty()) {
            return List.of();
        }

        return evaluations.stream()
                .map(this::applyThresholdRule)
                .peek(evaluationRepository::save)
                .toList();
    }

    private CandidateEvaluation applyThresholdRule(CandidateEvaluation eval) {
        double weighted = eval.weightedScore();
        double mustHave = eval.mustHaveMatchRatio();

        Recommendation recommendation;
        List<String> suggestions = eval.improvementSuggestions();

        if (weighted >= HIRE_WEIGHTED_THRESHOLD && mustHave >= HIRE_MUST_HAVE_THRESHOLD) {
            recommendation = Recommendation.HIRE;
        } else if (weighted >= BORDERLINE_WEIGHTED_THRESHOLD) {
            recommendation = Recommendation.BORDERLINE;
            if (suggestions == null || suggestions.isEmpty()) {
                suggestions = List.of(
                        "Probe missing must-have skills during technical screening.",
                        "Request concrete project examples demonstrating production depth."
                );
            }
        } else {
            recommendation = Recommendation.NO_HIRE;
        }

        return new CandidateEvaluation(
                eval.candidateId(),
                eval.resumeId(),
                eval.candidateName(),
                eval.yearsOfExperience(),
                eval.mustHaveMatchRatio(),
                eval.niceToHaveMatchRatio(),
                eval.weightedScore(),
                Round.ROUND_3,
                recommendation,
                eval.strengths(),
                eval.gaps(),
                suggestions,
                eval.citations()
        );
    }
}
