package com.jobmatch.llm;

import static org.assertj.core.api.Assertions.assertThat;

import com.jobmatch.llm.MatchResult.Importance;
import com.jobmatch.llm.MatchResult.Requirement;
import java.util.List;
import org.junit.jupiter.api.Test;

class ScoreCalculatorTest {

    private static MatchResult result(int llmScore, Requirement... reqs) {
        return new MatchResult("", "", List.of(reqs), llmScore, List.of(), List.of(), "");
    }

    private static Requirement must(boolean matched) { return new Requirement("m", Importance.MUST, matched, ""); }
    private static Requirement nice(boolean matched) { return new Requirement("n", Importance.NICE, matched, ""); }

    @Test
    void mustWeighsTwiceAsMuchAsNice() {
        // matched: 1 MUST (2) of total 2 MUST + 1 NICE = 5 -> 40%
        assertThat(ScoreCalculator.coverage(result(0, must(true), must(false), nice(false)))).isEqualTo(40);
        // matched: 1 NICE (1) of 5 -> 20%
        assertThat(ScoreCalculator.coverage(result(0, must(false), must(false), nice(true)))).isEqualTo(20);
    }

    @Test
    void finalScoreBlendsCoverageAndModelScore() {
        // coverage 100, model 50 -> 0.7*100 + 0.3*50 = 85
        assertThat(ScoreCalculator.finalScore(result(50, must(true), nice(true)))).isEqualTo(85);
        // coverage 0, model 90 -> 27
        assertThat(ScoreCalculator.finalScore(result(90, must(false)))).isEqualTo(27);
    }

    @Test
    void edgesStayInRange() {
        assertThat(ScoreCalculator.finalScore(result(100, must(true)))).isEqualTo(100);
        assertThat(ScoreCalculator.finalScore(result(0, must(false)))).isZero();
        // no requirements: coverage falls back to the model's score
        assertThat(ScoreCalculator.finalScore(result(73))).isEqualTo(73);
    }
}
