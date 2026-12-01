package com.jobmatch.feedback;

import com.jobmatch.auth.TokenService;
import com.jobmatch.common.ApiException;
import com.jobmatch.events.EventService;
import com.jobmatch.events.EventType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Feedback", description = "In-app feedback from signed-in users")
public class FeedbackController {

    private static final int MAX_PER_DAY = 20;

    private final FeedbackRepository repo;
    private final EventService events;

    public FeedbackController(FeedbackRepository repo, EventService events) {
        this.repo = repo;
        this.events = events;
    }

    public record FeedbackRequest(
            @Min(1) @Max(5) Integer rating,
            @NotBlank @Size(max = 4000, message = "keep it under 4000 characters") String message,
            @Pattern(regexp = "^[a-z-]{0,40}$") String page) {}

    @PostMapping("/api/feedback")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Send feedback (optional 1-5 rating, message, which page)")
    public Map<String, Object> send(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody FeedbackRequest req) {
        long userId = TokenService.userId(jwt);
        if (repo.countByUserIdAndCreatedAtAfter(userId, Instant.now().minus(Duration.ofDays(1))) >= MAX_PER_DAY) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Thanks! That is enough feedback for today.");
        }
        Feedback f = repo.save(new Feedback(userId, req.rating(), req.message().strip(),
                req.page() == null || req.page().isBlank() ? null : req.page(), Instant.now()));
        events.record(EventType.FEEDBACK, userId, req.rating() == null ? null : "rating " + req.rating());
        return Map.of("id", f.getId());
    }
}
