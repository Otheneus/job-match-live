package com.jobmatch.common;

import org.springframework.http.HttpStatus;

/** Business error that maps straight to an HTTP status. */
public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String reason;

    public ApiException(HttpStatus status, String reason, String message) {
        super(message);
        this.status = status;
        this.reason = reason;
    }

    public static ApiException notFound(String what) {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", what + " not found");
    }

    public HttpStatus status() { return status; }
    public String reason() { return reason; }
}
