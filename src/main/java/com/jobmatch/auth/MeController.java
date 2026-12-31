package com.jobmatch.auth;

import com.jobmatch.auth.AuthDtos.MeResponse;
import com.jobmatch.common.ErrorReporter;
import com.jobmatch.events.EventService;
import com.jobmatch.events.EventType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Account")
public class MeController {

    private final MeService me;
    private final EventService events;
    private final ErrorReporter errors;

    public MeController(MeService me, EventService events, ErrorReporter errors) {
        this.me = me;
        this.events = events;
        this.errors = errors;
    }

    @GetMapping("/api/me")
    @Operation(summary = "The signed-in user and their analysis quota (also counts the daily visit)")
    public MeResponse get(@AuthenticationPrincipal Jwt jwt) {
        long id = TokenService.userId(jwt);
        var u = me.touch(id);
        events.recordVisit(id);
        return me.view(u);
    }

    @DeleteMapping("/api/me")
    @Operation(summary = "Delete my account with all my analyses and applications")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt) {
        long id = TokenService.userId(jwt);
        me.delete(id);
        events.record(EventType.ACCOUNT_DELETED, null, null);
        return ResponseEntity.noContent().build();
    }

    /** Public settings the React app needs before log-in. */
    /** Git commit of this build; Render sets RENDER_GIT_COMMIT. CI checks it to know the new version is live. */
    private static final String COMMIT = System.getenv().getOrDefault("RENDER_GIT_COMMIT", "unknown");

    @GetMapping("/api/config")
    public Map<String, String> config() {
        return Map.of("sentryDsn", errors.publicDsn(), "environment", errors.environment(), "commit", COMMIT);
    }

    public record ClientError(@NotBlank @Size(max = 300) String message) {}

    /** The UI reports its own uncaught errors here too, so they show up even without Sentry. */
    @PostMapping("/api/client-errors")
    public ResponseEntity<Void> clientError(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ClientError e) {
        events.record(EventType.CLIENT_ERROR, TokenService.userId(jwt), e.message());
        return ResponseEntity.accepted().build();
    }
}
