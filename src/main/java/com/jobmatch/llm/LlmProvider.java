package com.jobmatch.llm;

/** Anything that can read a job posting and a CV and return a structured match. */
public interface LlmProvider {

    /** Short id shown in the API and UI, e.g. "anthropic" or "fake". */
    String name();

    /** Model id used, e.g. "claude-opus-5-5". */
    String model();

    MatchResult analyze(String jobText, String cvText);
}
