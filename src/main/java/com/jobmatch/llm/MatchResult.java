package com.jobmatch.llm;

import java.util.List;

/**
 * What an LLM provider returns after {@link MatchResultParser} has checked it.
 * Every list is non-null, every string is trimmed, and the score is inside 0..100.
 */
public record MatchResult(
        String jobTitle,
        String company,
        List<Requirement> requirements,
        int llmScore,
        List<String> missingSkills,
        List<CvSuggestion> suggestions,
        String summary) {

    public enum Importance { MUST, NICE }

    /** One requirement found in the job posting, and whether the CV shows it. */
    public record Requirement(String name, Importance importance, boolean matched, String evidence) {}

    /** A concrete edit to make in the CV. */
    public record CvSuggestion(String section, String suggestion) {}
}
