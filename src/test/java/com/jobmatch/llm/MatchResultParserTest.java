package com.jobmatch.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jobmatch.llm.MatchResult.Importance;
import org.junit.jupiter.api.Test;

class MatchResultParserTest {

    static final String VALID = """
            {
              "jobTitle": " Backend Engineer ",
              "company": "Acme",
              "requirements": [
                {"name": "Java", "importance": "MUST", "matched": true, "evidence": "5 years Java"},
                {"name": "Kafka", "importance": "MUST", "matched": false, "evidence": ""},
                {"name": "java", "importance": "NICE", "matched": false, "evidence": "duplicate"},
                {"name": "Kubernetes", "importance": "nice", "matched": false, "evidence": ""}
              ],
              "score": 64,
              "missingSkills": ["Kubernetes", " ", "kubernetes"],
              "suggestions": [
                {"section": "", "suggestion": "Mention the Kafka consumer you wrote"},
                {"section": "Skills", "suggestion": ""}
              ],
              "summary": "Good fit."
            }
            """;

    @Test
    void parsesAndCleansValidAnswer() {
        MatchResult r = MatchResultParser.parse(VALID);

        assertThat(r.jobTitle()).isEqualTo("Backend Engineer");
        assertThat(r.llmScore()).isEqualTo(64);
        // duplicate "java" dropped, lower-case "nice" accepted
        assertThat(r.requirements()).extracting(MatchResult.Requirement::name).containsExactly("Java", "Kafka", "Kubernetes");
        assertThat(r.requirements().get(2).importance()).isEqualTo(Importance.NICE);
        // listed skills deduped case-insensitively, blank dropped, unmatched MUST "Kafka" added
        assertThat(r.missingSkills()).containsExactly("Kubernetes", "Kafka");
        // empty suggestion dropped, empty section becomes "General"
        assertThat(r.suggestions()).hasSize(1);
        assertThat(r.suggestions().get(0).section()).isEqualTo("General");
    }

    @Test
    void acceptsMarkdownFences() {
        MatchResult r = MatchResultParser.parse("```json\n" + VALID + "\n```");
        assertThat(r.company()).isEqualTo("Acme");
    }

    @Test
    void rejectsScoreOutOfRange() {
        assertThatThrownBy(() -> MatchResultParser.parse(VALID.replace("\"score\": 64", "\"score\": 140")))
                .isInstanceOf(LlmException.class).hasMessageContaining("between 0 and 100");
    }

    @Test
    void rejectsNonIntegerScore() {
        assertThatThrownBy(() -> MatchResultParser.parse(VALID.replace("\"score\": 64", "\"score\": \"high\"")))
                .isInstanceOf(LlmException.class).hasMessageContaining("integer");
    }

    @Test
    void rejectsUnknownImportance() {
        assertThatThrownBy(() -> MatchResultParser.parse(VALID.replace("\"MUST\", \"matched\": true", "\"CRITICAL\", \"matched\": true")))
                .isInstanceOf(LlmException.class).hasMessageContaining("MUST or NICE");
    }

    @Test
    void rejectsMissingArraysAndEmptyRequirements() {
        assertThatThrownBy(() -> MatchResultParser.parse("{\"score\": 5}"))
                .isInstanceOf(LlmException.class).hasMessageContaining("requirements must be an array");
        String empty = """
                {"jobTitle":"","company":"","requirements":[],"score":5,"missingSkills":[],"suggestions":[],"summary":""}
                """;
        assertThatThrownBy(() -> MatchResultParser.parse(empty))
                .isInstanceOf(LlmException.class).hasMessageContaining("no requirements");
    }

    @Test
    void rejectsGarbage() {
        assertThatThrownBy(() -> MatchResultParser.parse("Sure! Here is the analysis"))
                .isInstanceOf(LlmException.class).hasMessageContaining("not valid JSON");
        assertThatThrownBy(() -> MatchResultParser.parse("[1,2]"))
                .isInstanceOf(LlmException.class).hasMessageContaining("not a JSON object");
        assertThatThrownBy(() -> MatchResultParser.parse("  "))
                .isInstanceOf(LlmException.class).hasMessageContaining("empty");
    }

    @Test
    void rejectsBlankRequirementName() {
        assertThatThrownBy(() -> MatchResultParser.parse(VALID.replace("\"name\": \"Java\"", "\"name\": \"  \"")))
                .isInstanceOf(LlmException.class).hasMessageContaining("name must not be blank");
    }

    @Test
    void nearDuplicateMissingSkillsAreMergedButDistinctOnesKept() {
        // Seen live: the model listed a gap and the unmatched MUST requirement repeated it in other words.
        String json = """
            {"jobTitle":"Dev","company":"","score":70,"summary":"",
             "requirements":[
               {"name":"Git and pull requests","importance":"MUST","matched":false,"evidence":""},
               {"name":"JavaScript","importance":"MUST","matched":false,"evidence":""},
               {"name":"C++","importance":"MUST","matched":false,"evidence":""}],
             "missingSkills":["Git pull request workflow (not explicitly shown)","Java","Docker experience","docker"],
             "suggestions":[]}
            """;
        assertThat(MatchResultParser.parse(json).missingSkills())
                .containsExactly("Git pull request workflow (not explicitly shown)", "Java", "Docker experience",
                        "JavaScript", "C++");
    }
}
