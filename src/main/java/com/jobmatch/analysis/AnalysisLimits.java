package com.jobmatch.analysis;

import com.jobmatch.common.ApiException;
import com.jobmatch.config.LimitProperties;
import com.jobmatch.events.EventRepository;
import com.jobmatch.events.EventService;
import com.jobmatch.events.EventType;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Per-user and global caps on analyses, counted from ANALYSIS_REQUESTED events in the database,
 * so they survive restarts. The global cap is the hard ceiling on what the deploy can spend.
 */
@Component
public class AnalysisLimits {

    private final LimitProperties props;
    private final EventRepository events;
    private final EventService eventService;

    public AnalysisLimits(LimitProperties props, EventRepository events, EventService eventService) {
        this.props = props;
        this.events = events;
        this.eventService = eventService;
    }

    /** Throws 429 if this user may not run another analysis now. */
    public void check(long userId) {
        Instant now = Instant.now();
        if (props.userPerMinute() > 0 && count(userId, now.minus(Duration.ofMinutes(1))) >= props.userPerMinute()) {
            deny(userId, "minute", "Too many analyses in a row. Wait a minute and try again.");
        }
        if (props.userDaily() > 0 && count(userId, now.minus(Duration.ofDays(1))) >= props.userDaily()) {
            deny(userId, "user-daily", "You have used your " + props.userDaily()
                    + " analyses for the last 24 hours. Try again tomorrow.");
        }
        if (props.globalDaily() > 0 && events.countByTypeAndCreatedAtAfter(EventType.ANALYSIS_REQUESTED,
                now.minus(Duration.ofDays(1))) >= props.globalDaily()) {
            deny(userId, "global-daily", "The app has reached its daily analysis budget. Try again tomorrow.");
        }
    }

    /** Analyses this user can still run in the current 24 h window (-1 = unlimited). */
    public int leftToday(long userId) {
        if (props.userDaily() <= 0) return -1;
        long used = count(userId, Instant.now().minus(Duration.ofDays(1)));
        return (int) Math.max(0, props.userDaily() - used);
    }

    public int dailyLimit() {
        return props.userDaily();
    }

    private long count(long userId, Instant since) {
        return events.countByTypeAndUserIdAndCreatedAtAfter(EventType.ANALYSIS_REQUESTED, userId, since);
    }

    private void deny(long userId, String which, String message) {
        eventService.record(EventType.RATE_LIMITED, userId, which);
        throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", message);
    }
}
