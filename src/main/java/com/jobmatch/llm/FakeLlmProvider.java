package com.jobmatch.llm;

import com.jobmatch.llm.MatchResult.CvSuggestion;
import com.jobmatch.llm.MatchResult.Importance;
import com.jobmatch.llm.MatchResult.Requirement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import tools.jackson.databind.json.JsonMapper;

/**
 * Deterministic stand-in for the LLM, used in tests and whenever ANTHROPIC_API_KEY is not set.
 * It looks for a fixed list of skills: a skill in the posting is a requirement, NICE if its
 * line mentions "nice to have", "bonus" or "plus", MUST otherwise. Same input, same output.
 */
public class FakeLlmProvider implements LlmProvider {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** Display name -> regex (case-insensitive, word-bounded). Order = output order. */
    static final Map<String, String> SKILLS = new LinkedHashMap<>();
    static {
        SKILLS.put("Java", "java(?!script)");
        SKILLS.put("Spring Boot", "spring(\\s|-)?boot|spring");
        SKILLS.put("Kotlin", "kotlin");
        SKILLS.put("Python", "python");
        SKILLS.put("JavaScript", "javascript|js");
        SKILLS.put("TypeScript", "typescript|ts");
        SKILLS.put("React", "react(\\.js)?");
        SKILLS.put("Angular", "angular");
        SKILLS.put("Node.js", "node(\\.js)?");
        SKILLS.put("SQL", "sql");
        SKILLS.put("PostgreSQL", "postgres(ql)?");
        SKILLS.put("MySQL", "mysql");
        SKILLS.put("MongoDB", "mongo(db)?");
        SKILLS.put("Redis", "redis");
        SKILLS.put("Kafka", "kafka");
        SKILLS.put("REST APIs", "restful|rest\\s+apis?");
        SKILLS.put("GraphQL", "graphql");
        SKILLS.put("Microservices", "micro-?services?");
        SKILLS.put("Docker", "docker");
        SKILLS.put("Kubernetes", "kubernetes|k8s");
        SKILLS.put("AWS", "aws|amazon web services");
        SKILLS.put("Azure", "azure");
        SKILLS.put("GCP", "gcp|google cloud");
        SKILLS.put("CI/CD", "ci/cd|github actions|gitlab ci|jenkins");
        SKILLS.put("Git", "git");
        SKILLS.put("Linux", "linux");
        SKILLS.put("Testing", "junit|unit tests?|testing|tdd");
        SKILLS.put("C#", "c#|\\.net");
        SKILLS.put("C++", "c\\+\\+");
        SKILLS.put("Go", "golang");
        SKILLS.put("Machine Learning", "machine learning|ml");
        SKILLS.put("LLM APIs", "llms?|openai|anthropic|claude");
    }

    private static final Pattern NICE_LINE = Pattern.compile("nice[- ]to[- ]have|bonus|\\bplus\\b|preferred|optional",
            Pattern.CASE_INSENSITIVE);

    @Override public String name() { return "fake"; }
    @Override public String model() { return "keyword-matcher"; }

    @Override
    public MatchResult analyze(String jobText, String cvText) {
        String[] jobLines = jobText.split("\\R");
        List<Requirement> reqs = new ArrayList<>();
        for (Map.Entry<String, String> skill : SKILLS.entrySet()) {
            Pattern p = word(skill.getValue());
            Importance importance = null;
            for (String line : jobLines) {
                if (p.matcher(line).find()) {
                    Importance here = NICE_LINE.matcher(line).find() ? Importance.NICE : Importance.MUST;
                    if (importance == null || here == Importance.MUST) importance = here;
                }
            }
            if (importance == null) continue;
            String evidence = firstLine(cvText, p);
            reqs.add(new Requirement(skill.getKey(), importance, evidence != null, evidence == null ? "" : evidence));
        }
        if (reqs.isEmpty()) {
            reqs.add(new Requirement("Relevant experience", Importance.MUST, !cvText.isBlank(), ""));
        }

        List<String> missing = reqs.stream().filter(r -> !r.matched()).map(Requirement::name).toList();
        List<CvSuggestion> suggestions = new ArrayList<>();
        for (String m : missing) {
            suggestions.add(new CvSuggestion("Skills",
                    "If you have used " + m + ", name it explicitly and add one line on what you built with it."));
        }
        suggestions.add(new CvSuggestion("Experience",
                "Start bullet points with a result and a number, e.g. \"Cut API latency by 40% by ...\"."));

        long matched = reqs.stream().filter(Requirement::matched).count();
        int score = (int) Math.round(100.0 * matched / reqs.size());
        String summary = "Offline keyword match (no LLM key set): the CV covers " + matched + " of " + reqs.size()
                + " detected requirements. Set ANTHROPIC_API_KEY for a real analysis.";

        // Round-trip through the same validation as real model output.
        return MatchResultParser.parse(toJson(firstNonBlankLine(jobText), reqs, score, missing, suggestions, summary));
    }

    private static Pattern word(String regex) {
        return Pattern.compile("(?<![\\w+#])(" + regex + ")(?![\\w+#])", Pattern.CASE_INSENSITIVE);
    }

    private static String firstLine(String text, Pattern p) {
        for (String line : text.split("\\R")) {
            if (p.matcher(line).find()) {
                String t = line.strip();
                return t.length() > 160 ? t.substring(0, 157) + "..." : t;
            }
        }
        return null;
    }

    private static String firstNonBlankLine(String text) {
        for (String line : text.split("\\R")) {
            String t = line.strip();
            if (!t.isEmpty()) return t.length() > 120 ? t.substring(0, 120) : t;
        }
        return "";
    }

    private static String toJson(String title, List<Requirement> reqs, int score, List<String> missing,
                                 List<CvSuggestion> suggestions, String summary) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("jobTitle", title);
        m.put("company", "");
        m.put("requirements", reqs);
        m.put("score", score);
        m.put("missingSkills", missing);
        m.put("suggestions", suggestions);
        m.put("summary", summary);
        return JSON.writeValueAsString(m);
    }
}
