package com.jobmatch.admin;

import com.jobmatch.auth.MeService;
import com.jobmatch.auth.TokenService;
import com.jobmatch.common.ApiException;
import com.jobmatch.events.AppEvent;
import com.jobmatch.events.EventRepository;
import com.jobmatch.events.EventType;
import com.jobmatch.feedback.Feedback;
import com.jobmatch.feedback.FeedbackRepository;
import com.jobmatch.user.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Product numbers for the owner: users, analyses, activity, errors and feedback. ADMIN_EMAILS only. */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Admin", description = "Usage stats and feedback (accounts listed in ADMIN_EMAILS)")
public class AdminController {

    private final MeService me;
    private final UserRepository users;
    private final EventRepository events;
    private final FeedbackRepository feedback;

    public AdminController(MeService me, UserRepository users, EventRepository events, FeedbackRepository feedback) {
        this.me = me;
        this.users = users;
        this.events = events;
        this.feedback = feedback;
    }

    public record Window(long d1, long d7, long d30) {}

    public record Day(String day, long signups, long analyses, long failedAnalyses, long activeUsers,
                      long applications, long errors) {}

    public record FeedbackView(long id, Long userId, Integer rating, String message, String page, Instant createdAt) {
        static FeedbackView of(Feedback f) {
            return new FeedbackView(f.getId(), f.getUserId(), f.getRating(), f.getMessage(), f.getPage(), f.getCreatedAt());
        }
    }

    public record ErrorView(String type, String detail, Instant at) {
        static ErrorView of(AppEvent e) {
            return new ErrorView(e.getType().name(), e.getDetail(), e.getCreatedAt());
        }
    }

    public record Stats(long totalUsers, Window signups, Window activeUsers, Window analyses, Window failedAnalyses,
                        Window rateLimited, Window applications, Window feedback, Window serverErrors,
                        Window clientErrors, List<Day> daily, List<ErrorView> recentErrors) {}

    @GetMapping("/stats")
    @Transactional(readOnly = true)
    @Operation(summary = "Signups, active users, analyses, errors: last 1/7/30 days plus a 30-day daily series")
    public Stats stats(@AuthenticationPrincipal Jwt jwt) {
        requireAdmin(jwt);
        Instant now = Instant.now();
        return new Stats(
                users.count(),
                window(EventType.SIGNUP, now),
                new Window(events.countActiveUsersSince(now.minus(Duration.ofDays(1))),
                        events.countActiveUsersSince(now.minus(Duration.ofDays(7))),
                        events.countActiveUsersSince(now.minus(Duration.ofDays(30)))),
                window(EventType.ANALYSIS_REQUESTED, now),
                window(EventType.ANALYSIS_FAILED, now),
                window(EventType.RATE_LIMITED, now),
                window(EventType.APPLICATION_CREATED, now),
                window(EventType.FEEDBACK, now),
                window(EventType.SERVER_ERROR, now),
                window(EventType.CLIENT_ERROR, now),
                daily(now),
                events.findTop20ByTypeInOrderByCreatedAtDesc(List.of(EventType.SERVER_ERROR, EventType.CLIENT_ERROR))
                        .stream().map(ErrorView::of).toList());
    }

    @GetMapping("/feedback")
    @Transactional(readOnly = true)
    @Operation(summary = "Latest 200 feedback messages")
    public List<FeedbackView> feedback(@AuthenticationPrincipal Jwt jwt) {
        requireAdmin(jwt);
        return feedback.findTop200ByOrderByCreatedAtDesc().stream().map(FeedbackView::of).toList();
    }

    private Window window(EventType type, Instant now) {
        return new Window(events.countByTypeAndCreatedAtAfter(type, now.minus(Duration.ofDays(1))),
                events.countByTypeAndCreatedAtAfter(type, now.minus(Duration.ofDays(7))),
                events.countByTypeAndCreatedAtAfter(type, now.minus(Duration.ofDays(30))));
    }

    /** One row per UTC day for the last 30 days, zero-filled. */
    private List<Day> daily(Instant now) {
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        LocalDate first = today.minusDays(29);
        Instant since = first.atStartOfDay(ZoneOffset.UTC).toInstant().minus(1, ChronoUnit.MILLIS);

        Map<String, Map<String, Long>> byDay = new LinkedHashMap<>();
        for (Object[] r : events.dailyCounts(since)) {
            byDay.computeIfAbsent((String) r[0], k -> new LinkedHashMap<>()).put((String) r[1], ((Number) r[2]).longValue());
        }
        Map<String, Long> active = new LinkedHashMap<>();
        for (Object[] r : events.dailyActiveUsers(since)) active.put((String) r[0], ((Number) r[1]).longValue());

        List<Day> out = new ArrayList<>();
        for (LocalDate d = first; !d.isAfter(today); d = d.plusDays(1)) {
            String key = d.toString();
            Map<String, Long> m = byDay.getOrDefault(key, Map.of());
            out.add(new Day(key, m.getOrDefault("SIGNUP", 0L), m.getOrDefault("ANALYSIS_REQUESTED", 0L),
                    m.getOrDefault("ANALYSIS_FAILED", 0L), active.getOrDefault(key, 0L),
                    m.getOrDefault("APPLICATION_CREATED", 0L),
                    m.getOrDefault("SERVER_ERROR", 0L) + m.getOrDefault("CLIENT_ERROR", 0L)));
        }
        return out;
    }

    private void requireAdmin(Jwt jwt) {
        if (!me.isAdmin(me.find(TokenService.userId(jwt)))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_ADMIN", "Admins only.");
        }
    }
}
