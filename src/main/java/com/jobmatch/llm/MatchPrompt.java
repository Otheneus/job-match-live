package com.jobmatch.llm;

import java.util.List;
import java.util.Map;

/** The system prompt, the user message, and the JSON schema the model must answer with. */
public final class MatchPrompt {

    private MatchPrompt() {}

    public static final String SYSTEM = """
            You are a careful technical recruiter. You compare one job posting with one CV.

            1. Extract the concrete requirements from the job posting: skills, tools, languages,
               years of experience, degrees. Mark each one MUST (required) or NICE (nice to have,
               bonus, plus). Keep names short, e.g. "Spring Boot", "PostgreSQL", "3+ years Java".
            2. For each requirement decide if the CV clearly shows it. Quote or paraphrase the CV
               line as evidence, or leave evidence empty when it is missing. Do not guess.
            3. Give an overall fit score from 0 to 100.
            4. List the missing skills, most important first.
            5. Suggest specific CV edits. Only suggest wording for experience the CV already
               implies; never invent experience the candidate does not have.
            6. Write a two-sentence summary.

            Use the job title and company from the posting, or an empty string if not stated.
            """;

    public static String userMessage(String jobText, String cvText) {
        return "<job_posting>\n" + jobText.strip() + "\n</job_posting>\n\n<cv>\n" + cvText.strip() + "\n</cv>";
    }

    /** JSON schema for structured output. Range checks (0..100) are done by {@link MatchResultParser}. */
    public static Map<String, Object> schema() {
        Map<String, Object> str = Map.of("type", "string");
        Map<String, Object> requirement = Map.of(
                "type", "object",
                "additionalProperties", false,
                "required", List.of("name", "importance", "matched", "evidence"),
                "properties", Map.of(
                        "name", str,
                        "importance", Map.of("type", "string", "enum", List.of("MUST", "NICE")),
                        "matched", Map.of("type", "boolean"),
                        "evidence", str));
        Map<String, Object> suggestion = Map.of(
                "type", "object",
                "additionalProperties", false,
                "required", List.of("section", "suggestion"),
                "properties", Map.of("section", str, "suggestion", str));
        return Map.of(
                "type", "object",
                "additionalProperties", false,
                "required", List.of("jobTitle", "company", "requirements", "score",
                        "missingSkills", "suggestions", "summary"),
                "properties", Map.of(
                        "jobTitle", str,
                        "company", str,
                        "requirements", Map.of("type", "array", "items", requirement),
                        "score", Map.of("type", "integer"),
                        "missingSkills", Map.of("type", "array", "items", str),
                        "suggestions", Map.of("type", "array", "items", suggestion),
                        "summary", str));
    }
}
