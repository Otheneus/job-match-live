package com.jobmatch.llm;

/** The model call failed, was refused, or gave output that did not pass validation. */
public class LlmException extends RuntimeException {
    public LlmException(String message) { super(message); }
    public LlmException(String message, Throwable cause) { super(message, cause); }
}
