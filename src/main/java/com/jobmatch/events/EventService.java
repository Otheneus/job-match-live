package com.jobmatch.events;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Writes product events, each in its own short transaction (callers record them outside their
 * own transactions). A failed write is logged and never breaks the request.
 */
@Service
public class EventService {

    private static final Logger log = LoggerFactory.getLogger(EventService.class);

    private final EventRepository repo;

    public EventService(EventRepository repo) {
        this.repo = repo;
    }

    public void record(EventType type, Long userId, String detail) {
        try {
            repo.save(new AppEvent(type, userId, detail, Instant.now()));
        } catch (RuntimeException e) {
            log.warn("could not record event {}: {}", type, e.toString());
        }
    }

    /** One VISIT per user per UTC day. */
    public void recordVisit(long userId) {
        Instant dayStart = Instant.now().truncatedTo(ChronoUnit.DAYS);
        if (!repo.existsByTypeAndUserIdAndCreatedAtAfter(EventType.VISIT, userId, dayStart.minusMillis(1))) {
            record(EventType.VISIT, userId, null);
        }
    }
}
