package com.jobmatch.auth;

import com.jobmatch.auth.AuthDtos.AuthResponse;
import com.jobmatch.auth.AuthDtos.LoginRequest;
import com.jobmatch.auth.AuthDtos.SignupRequest;
import com.jobmatch.common.ApiException;
import com.jobmatch.config.LimitProperties;
import com.jobmatch.events.EventService;
import com.jobmatch.events.EventType;
import com.jobmatch.user.AppUser;
import com.jobmatch.user.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import java.time.Instant;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth", description = "Sign up and log in with e-mail and password; returns a JWT")
public class AuthController {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final MeService me;
    private final EventService events;
    private final IpRateLimiter signupLimiter;
    private final IpRateLimiter failedLoginLimiter;

    public AuthController(UserRepository users, PasswordEncoder encoder, TokenService tokens, MeService me,
                          EventService events, LimitProperties limits) {
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
        this.me = me;
        this.events = events;
        this.signupLimiter = new IpRateLimiter(limits.signupsPerIpHourly(), Duration.ofHours(1));
        this.failedLoginLimiter = new IpRateLimiter(limits.failedLoginsPerIpHourly(), Duration.ofHours(1));
    }

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an account and get a token")
    public AuthResponse signup(@Valid @RequestBody SignupRequest req, HttpServletRequest http) {
        String ip = IpRateLimiter.clientIp(http);
        if (signupLimiter.isLimited(ip)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                    "Too many sign-ups from your network. Try again in an hour.");
        }
        String email = req.email();
        if (users.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "An account with this e-mail already exists. Log in instead.");
        }
        AppUser u;
        try {
            u = users.save(new AppUser(email, encoder.encode(req.password()), Instant.now()));
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "An account with this e-mail already exists. Log in instead.");
        }
        signupLimiter.hit(ip);
        events.record(EventType.SIGNUP, u.getId(), null);
        events.recordVisit(u.getId());
        return new AuthResponse(tokens.issue(u), me.view(u));
    }

    @PostMapping("/login")
    @Operation(summary = "Log in and get a token")
    public AuthResponse login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        String ip = IpRateLimiter.clientIp(http);
        if (failedLoginLimiter.isLimited(ip)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                    "Too many failed log-ins. Try again in an hour.");
        }
        AppUser u = users.findByEmail(req.email())
                .filter(x -> encoder.matches(req.password(), x.getPasswordHash()))
                .orElse(null);
        if (u == null) {
            failedLoginLimiter.hit(ip);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "Wrong e-mail or password.");
        }
        events.record(EventType.LOGIN, u.getId(), null);
        events.recordVisit(u.getId());
        return new AuthResponse(tokens.issue(u), me.view(u));
    }
}
