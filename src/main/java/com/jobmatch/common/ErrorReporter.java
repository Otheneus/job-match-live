package com.jobmatch.common;

import com.jobmatch.events.EventService;
import com.jobmatch.events.EventType;
import io.sentry.Sentry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Error tracking. Every unexpected error is logged and counted as a SERVER_ERROR event (shown on
 * the admin page). When SENTRY_DSN is set it also goes to Sentry with its stack trace.
 */
@Component
public class ErrorReporter {

    private static final Logger log = LoggerFactory.getLogger(ErrorReporter.class);

    private final EventService events;
    private final boolean sentry;
    private final String dsn;
    private final String environment;

    public ErrorReporter(EventService events,
                         @Value("${app.sentry.dsn:}") String dsn,
                         @Value("${app.sentry.environment:production}") String environment) {
        this.events = events;
        this.dsn = dsn == null ? "" : dsn.strip();
        this.environment = environment;
        this.sentry = !this.dsn.isEmpty();
        if (sentry) {
            Sentry.init(o -> {
                o.setDsn(this.dsn);
                o.setEnvironment(environment);
                o.setSendDefaultPii(false);
            });
            log.info("Sentry error tracking on ({})", environment);
        } else {
            log.info("Sentry off (no SENTRY_DSN); errors are logged and counted on the admin page");
        }
    }

    /** An unexpected failure: 500 to the client. */
    public void serverError(Throwable e, String where, Long userId) {
        log.error("unhandled error in {}", where, e);
        events.record(EventType.SERVER_ERROR, userId, e.getClass().getSimpleName() + " in " + where);
        capture(e, where);
    }

    /** An upstream (LLM) failure: worth seeing in Sentry, but not our bug. */
    public void upstreamError(Throwable e, String where) {
        log.warn("upstream error in {}: {}", where, e.getMessage());
        capture(e, where);
    }

    private void capture(Throwable e, String where) {
        if (sentry) {
            Sentry.withScope(scope -> {
                scope.setTag("where", where);
                Sentry.captureException(e);
            });
        }
    }

    /** The DSN is public by design (browsers send to it), so the React app may read it. */
    public String publicDsn() { return dsn; }
    public String environment() { return environment; }
}
