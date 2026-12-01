package com.jobmatch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** Small limits in their own Spring context, so the other tests are not affected. */
@TestPropertySource(properties = {
        "app.limits.user-daily=2",
        "app.limits.user-per-minute=100",
        "app.limits.global-daily=3",
        "app.limits.signups-per-ip-hourly=0",
        "app.limits.failed-logins-per-ip-hourly=3"
})
class RateLimitApiTest extends ApiTestBase {

    private Resp analyze(String t) {
        return callAs(t, "POST", "/api/analyses", Map.of("jobText", JOB, "cvText", CV));
    }

    @Test
    void perUserThenGlobalDailyLimit() {
        assertThat(analyze(token).status()).isEqualTo(201);
        assertThat(get("/api/me").body().get("analysesLeftToday").asInt()).isEqualTo(1);
        assertThat(analyze(token).status()).isEqualTo(201);

        Resp third = analyze(token);
        assertThat(third.status()).isEqualTo(429);
        assertThat(third.reason()).isEqualTo("RATE_LIMITED");
        assertThat(get("/api/me").body().get("analysesLeftToday").asInt()).isZero();

        // A second user still has a personal quota, but the global cap (3 per day) stops them after one.
        String other = signup(uniqueEmail());
        assertThat(analyze(other).status()).isEqualTo(201);
        Resp global = analyze(other);
        assertThat(global.status()).isEqualTo(429);
        assertThat(global.body().get("detail").asString()).contains("daily analysis budget");
    }

    @Test
    void failedLoginsAreThrottled() {
        String email = uniqueEmail();
        signup(email);
        for (int i = 0; i < 3; i++) {
            Resp r = callAs(null, "POST", "/api/auth/login", Map.of("email", email, "password", "wrong-password-" + i));
            assertThat(r.status()).isEqualTo(401);
        }
        Resp blocked = callAs(null, "POST", "/api/auth/login", Map.of("email", email, "password", PASSWORD));
        assertThat(blocked.status()).isEqualTo(429);
    }
}
