package com.jobmatch.llm;

import com.jobmatch.llm.MatchResult.Importance;
import com.jobmatch.llm.MatchResult.Requirement;

/**
 * Final score = 70% requirement coverage + 30% the model's own score.
 *
 * Coverage is computed here, not by the model: MUST requirements weigh 2, NICE weigh 1.
 * That keeps the number explainable ("you match 5 of 7 must-haves") and stable between runs,
 * while the model's score still adds judgement about seniority and depth.
 */
public final class ScoreCalculator {

    static final double COVERAGE_WEIGHT = 0.7;
    static final int MUST_WEIGHT = 2;
    static final int NICE_WEIGHT = 1;

    private ScoreCalculator() {}

    /** Weighted share of requirements the CV covers, 0..100. */
    public static int coverage(MatchResult r) {
        int total = 0;
        int matched = 0;
        for (Requirement req : r.requirements()) {
            int w = req.importance() == Importance.MUST ? MUST_WEIGHT : NICE_WEIGHT;
            total += w;
            if (req.matched()) matched += w;
        }
        if (total == 0) return r.llmScore();
        return (int) Math.round(100.0 * matched / total);
    }

    public static int finalScore(MatchResult r) {
        double s = COVERAGE_WEIGHT * coverage(r) + (1 - COVERAGE_WEIGHT) * r.llmScore();
        return (int) Math.max(0, Math.min(100, Math.round(s)));
    }
}
