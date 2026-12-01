package com.jobmatch.llm;

import static org.assertj.core.api.Assertions.assertThat;

import com.jobmatch.llm.MatchResult.Importance;
import com.jobmatch.llm.MatchResult.Requirement;
import org.junit.jupiter.api.Test;

class FakeLlmProviderTest {

    private final FakeLlmProvider fake = new FakeLlmProvider();

    static final String JOB = """
            Java Developer
            Must have: Java, Spring Boot, PostgreSQL.
            Nice to have: Kafka.
            Our JavaScript team sits next door.
            """;

    @Test
    void detectsMustAndNiceAndMatchesCv() {
        MatchResult r = fake.analyze(JOB, "I write Java and Spring Boot services on Postgres.");

        assertThat(r.jobTitle()).isEqualTo("Java Developer");
        assertThat(r.requirements()).extracting(Requirement::name)
                .containsExactly("Java", "Spring Boot", "JavaScript", "PostgreSQL", "Kafka");
        Requirement kafka = r.requirements().stream().filter(q -> q.name().equals("Kafka")).findFirst().orElseThrow();
        assertThat(kafka.importance()).isEqualTo(Importance.NICE);
        assertThat(kafka.matched()).isFalse();
        assertThat(r.missingSkills()).containsExactly("JavaScript", "Kafka");
        assertThat(r.llmScore()).isEqualTo(60);
    }

    @Test
    void isDeterministic() {
        String cv = "Java, Kafka";
        assertThat(fake.analyze(JOB, cv)).isEqualTo(fake.analyze(JOB, cv));
    }

    @Test
    void postingWithoutKnownSkillsStillGivesAResult() {
        MatchResult r = fake.analyze("Barista wanted. Must love coffee.", "I love coffee.");
        assertThat(r.requirements()).hasSize(1);
        assertThat(ScoreCalculator.finalScore(r)).isBetween(0, 100);
    }
}
