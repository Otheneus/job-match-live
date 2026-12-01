package com.jobmatch.common;

import com.jobmatch.llm.LlmException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Every error leaves the API as RFC 9457 ProblemDetail JSON. Bean Validation errors come
 * from the parent class (400 with "detail"); our own errors add a machine-readable "reason".
 * Anything unexpected becomes a 500 and goes to the ErrorReporter (Sentry + admin counter).
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private final ErrorReporter errors;

    public ApiExceptionHandler(ErrorReporter errors) {
        this.errors = errors;
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ProblemDetail> api(ApiException e) {
        return problem(e.status(), e.reason(), e.getMessage());
    }

    /** The model call failed, refused, or returned JSON that did not pass validation. */
    @ExceptionHandler(LlmException.class)
    ResponseEntity<ProblemDetail> llm(LlmException e, HttpServletRequest req) {
        errors.upstreamError(e, req.getMethod() + " " + req.getRequestURI());
        return problem(HttpStatus.BAD_GATEWAY, "LLM_ERROR", e.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> integrity(DataIntegrityViolationException e) {
        return problem(HttpStatus.CONFLICT, "CONSTRAINT", "Request violates a data constraint.");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> unexpected(Exception e, HttpServletRequest req) {
        errors.serverError(e, req.getMethod() + " " + req.getRequestURI(), currentUserId());
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL", "Something went wrong on our side. It has been reported.");
    }

    private static Long currentUserId() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a instanceof JwtAuthenticationToken t) {
            try {
                return Long.parseLong(t.getToken().getSubject());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String reason, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setProperty("reason", reason);
        return ResponseEntity.status(status).body(pd);
    }
}
