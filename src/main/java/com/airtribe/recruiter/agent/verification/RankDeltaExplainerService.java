package com.airtribe.recruiter.agent.verification;

import com.airtribe.recruiter.entities.CandidateEvaluation;
import com.airtribe.recruiter.entities.RankSnapshot;
import com.airtribe.recruiter.entities.RankedCandidate;
import com.airtribe.recruiter.entities.ScoringWeights;
import com.airtribe.recruiter.service.strategy.DeepAnalysisStage;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class RankDeltaExplainerService {

    /**
     * Explains rank changes between two consecutive RankSnapshots (Part B — Iterative Refinement).
     */
    public String explainSnapshotDiff(RankSnapshot previous, RankSnapshot current) {
        if (current == null || current.orderedCandidates().isEmpty()) {
            return "No candidates ranked in the current iteration.";
        }
        if (previous == null || previous.orderedCandidates().isEmpty()) {
            return "Initial ranking generated (iteration " + current.iterationNumber()
                    + ") for criteria: " + current.criteriaSummary();
        }

        Map<String, RankedCandidate> prevById = new HashMap<>();
        for (RankedCandidate rc : previous.orderedCandidates()) {
            prevById.put(rc.candidateId(), rc);
        }

        List<String> lines = new ArrayList<>();
        lines.add(String.format(
                Locale.ROOT,
                "Rank changes from iteration %d (%s) to iteration %d (%s):",
                previous.iterationNumber(), previous.criteriaSummary(),
                current.iterationNumber(), current.criteriaSummary()
        ));

        for (RankedCandidate curr : current.orderedCandidates()) {
            RankedCandidate prev = prevById.get(curr.candidateId());
            if (prev == null) {
                lines.add(String.format(
                        Locale.ROOT,
                        "- %s: NEW at #%d (score=%.3f, mustHave=%.2f, niceToHave=%.2f, exp=%.2f)",
                        curr.candidateId(), curr.rank(), curr.totalScore(),
                        curr.mustHaveRatio(), curr.niceToHaveRatio(), curr.experienceScore()
                ));
                continue;
            }

            int rankChange = prev.rank() - curr.rank(); // positive = moved UP
            double scoreDelta = curr.totalScore() - prev.totalScore();
            double mustHaveDelta = curr.mustHaveRatio() - prev.mustHaveRatio();
            double niceToHaveDelta = curr.niceToHaveRatio() - prev.niceToHaveRatio();
            double expDelta = curr.experienceScore() - prev.experienceScore();

            String movement = rankChange > 0
                    ? "UP +" + rankChange
                    : (rankChange < 0 ? "DOWN " + rankChange : "UNCHANGED");

            lines.add(String.format(
                    Locale.ROOT,
                    "- %s: #%d -> #%d (%s) | total %+.3f (mustHave %+.2f, niceToHave %+.2f, exp %+.2f)",
                    curr.candidateId(), prev.rank(), curr.rank(), movement,
                    scoreDelta, mustHaveDelta, niceToHaveDelta, expDelta
            ));
        }

        // Report candidates that dropped out of the shortlist
        Map<String, RankedCandidate> currById = new HashMap<>();
        for (RankedCandidate rc : current.orderedCandidates()) {
            currById.put(rc.candidateId(), rc);
        }
        for (RankedCandidate prev : previous.orderedCandidates()) {
            if (!currById.containsKey(prev.candidateId())) {
                lines.add(String.format(
                        Locale.ROOT,
                        "- %s: DROPPED OUT from #%d (prev score=%.3f)",
                        prev.candidateId(), prev.rank(), prev.totalScore()
                ));
            }
        }

        return String.join("\n", lines);
    }

    /**
     * Explains mathematically why Candidate A ranked higher/lower than Candidate B
     * (answers "Why did John rank higher than Jane?" deterministically).
     */
    public String explainPairwise(
            CandidateEvaluation a,
            CandidateEvaluation b,
            ScoringWeights weights,
            double minYears
    ) {
        if (a == null || b == null) {
            return "Both candidates are required to explain ranking differences.";
        }
        ScoringWeights w = (weights == null) ? ScoringWeights.defaults() : weights;

        double expScoreA = DeepAnalysisStage.computeExperienceScore(a.yearsOfExperience(), minYears);
        double expScoreB = DeepAnalysisStage.computeExperienceScore(b.yearsOfExperience(), minYears);

        double mustContribDiff = w.mustHaveWeight() * (a.mustHaveMatchRatio() - b.mustHaveMatchRatio());
        double niceContribDiff = w.niceToHaveWeight() * (a.niceToHaveMatchRatio() - b.niceToHaveMatchRatio());
        double expContribDiff = w.experienceWeight() * (expScoreA - expScoreB);
        double totalDiff = a.weightedScore() - b.weightedScore();

        CandidateEvaluation higher = totalDiff >= 0 ? a : b;
        CandidateEvaluation lower = totalDiff >= 0 ? b : a;

        return String.format(
                Locale.ROOT,
                "%s (%.3f) ranked ahead of %s (%.3f) by %+.3f.\n"
                        + "Breakdown (%s minus %s):\n"
                        + "- Must-have contribution: %+.3f (%.2f vs %.2f, weight %.2f)\n"
                        + "- Nice-to-have contribution: %+.3f (%.2f vs %.2f, weight %.2f)\n"
                        + "- Experience contribution: %+.3f (%.1f yrs / %.2f vs %.1f yrs / %.2f, weight %.2f)\n"
                        + "- Net weighted margin: %+.3f",
                higher.candidateName(), higher.weightedScore(),
                lower.candidateName(), lower.weightedScore(),
                Math.abs(totalDiff),
                a.candidateName(), b.candidateName(),
                mustContribDiff, a.mustHaveMatchRatio(), b.mustHaveMatchRatio(), w.mustHaveWeight(),
                niceContribDiff, a.niceToHaveMatchRatio(), b.niceToHaveMatchRatio(), w.niceToHaveWeight(),
                expContribDiff, a.yearsOfExperience(), expScoreA, b.yearsOfExperience(), expScoreB, w.experienceWeight(),
                totalDiff
        );
    }
}
