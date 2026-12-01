package com.jobmatch.events;

/** Product events. Stored as strings, so adding one needs no migration. */
public enum EventType {
    SIGNUP,
    LOGIN,
    /** First authenticated page load of the day; drives the active-user counts. */
    VISIT,
    /** Recorded before the LLM call, so failed and in-flight calls count against the limits too. */
    ANALYSIS_REQUESTED,
    ANALYSIS_FAILED,
    RATE_LIMITED,
    APPLICATION_CREATED,
    STATUS_CHANGED,
    FEEDBACK,
    ACCOUNT_DELETED,
    SERVER_ERROR,
    CLIENT_ERROR
}
