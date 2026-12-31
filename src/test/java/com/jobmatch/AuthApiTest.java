package com.jobmatch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class AuthApiTest extends ApiTestBase {

    @Test
    void signupLoginAndMe() {
        String email = uniqueEmail();
        Resp s = callAs(null, "POST", "/api/auth/signup", Map.of("email", "  " + email.toUpperCase() + " ", "password", PASSWORD));
        assertThat(s.status()).isEqualTo(201);
        assertThat(s.body().get("user").get("email").asString()).isEqualTo(email);
        assertThat(s.body().get("user").get("admin").asBoolean()).isFalse();

        Resp l = callAs(null, "POST", "/api/auth/login", Map.of("email", email, "password", PASSWORD));
        assertThat(l.status()).isEqualTo(200);
        String t = l.body().get("token").asString();

        Resp me = callAs(t, "GET", "/api/me", null);
        assertThat(me.status()).isEqualTo(200);
        assertThat(me.body().get("email").asString()).isEqualTo(email);
        assertThat(me.body().get("dailyLimit").asInt()).isEqualTo(1000);
        assertThat(me.body().get("analysesLeftToday").asInt()).isEqualTo(1000);
    }

    @Test
    void wrongPasswordDuplicateAndWeakPassword() {
        String email = uniqueEmail();
        assertThat(callAs(null, "POST", "/api/auth/signup", Map.of("email", email, "password", PASSWORD)).status()).isEqualTo(201);

        Resp dup = callAs(null, "POST", "/api/auth/signup", Map.of("email", email, "password", PASSWORD));
        assertThat(dup.status()).isEqualTo(409);
        assertThat(dup.reason()).isEqualTo("EMAIL_TAKEN");

        Resp bad = callAs(null, "POST", "/api/auth/login", Map.of("email", email, "password", "nope-nope-nope"));
        assertThat(bad.status()).isEqualTo(401);
        assertThat(bad.reason()).isEqualTo("BAD_CREDENTIALS");

        Resp weak = callAs(null, "POST", "/api/auth/signup", Map.of("email", uniqueEmail(), "password", "short"));
        assertThat(weak.status()).isEqualTo(400);
        Resp notEmail = callAs(null, "POST", "/api/auth/signup", Map.of("email", "not-an-email", "password", PASSWORD));
        assertThat(notEmail.status()).isEqualTo(400);
    }

    @Test
    void apiNeedsAToken() {
        assertThat(callAs(null, "GET", "/api/analyses", null).status()).isEqualTo(401);
        assertThat(callAs(null, "POST", "/api/analyses", Map.of("jobText", JOB, "cvText", CV)).status()).isEqualTo(401);
        assertThat(callAs("not.a.jwt", "GET", "/api/applications", null).status()).isEqualTo(401);
        // Public: config, LLM badge, health, docs
        assertThat(callAs(null, "GET", "/api/config", null).status()).isEqualTo(200);
        assertThat(callAs(null, "GET", "/api/config", null).body().get("commit").asString()).isNotBlank();
        assertThat(callAs(null, "GET", "/api/llm", null).status()).isEqualTo(200);
        assertThat(callAs(null, "GET", "/actuator/health", null).status()).isEqualTo(200);
    }

    @Test
    void usersOnlySeeTheirOwnData() {
        long analysisId = post("/api/analyses", Map.of("jobText", JOB, "cvText", CV)).body().get("id").asLong();
        long appId = post("/api/applications", Map.of("company", "Mine", "role", "Dev")).body().get("id").asLong();

        String other = signup(uniqueEmail());
        assertThat(callAs(other, "GET", "/api/analyses/" + analysisId, null).status()).isEqualTo(404);
        assertThat(callAs(other, "DELETE", "/api/analyses/" + analysisId, null).status()).isEqualTo(404);
        assertThat(callAs(other, "GET", "/api/applications/" + appId, null).status()).isEqualTo(404);
        assertThat(callAs(other, "PATCH", "/api/applications/" + appId + "/status", Map.of("status", "OFFER")).status())
                .isEqualTo(404);
        assertThat(callAs(other, "GET", "/api/analyses", null).body().size()).isZero();
        assertThat(callAs(other, "GET", "/api/applications", null).body().size()).isZero();
        assertThat(callAs(other, "GET", "/api/applications/stats", null).body().get("total").asLong()).isZero();

        // Cannot link someone else's analysis to an application.
        Resp link = callAs(other, "POST", "/api/applications", Map.of("company", "X", "role", "Y", "analysisId", analysisId));
        assertThat(link.status()).isEqualTo(400);
        assertThat(link.reason()).isEqualTo("UNKNOWN_ANALYSIS");

        // The owner still sees everything.
        assertThat(get("/api/analyses/" + analysisId).status()).isEqualTo(200);
        assertThat(get("/api/applications/" + appId).status()).isEqualTo(200);
    }

    @Test
    void deleteAccountRemovesData() {
        long analysisId = post("/api/analyses", Map.of("jobText", JOB, "cvText", CV)).body().get("id").asLong();
        assertThat(delete("/api/me").status()).isEqualTo(204);
        // The old token now points at no account.
        Resp after = get("/api/me");
        assertThat(after.status()).isEqualTo(401);
        assertThat(after.reason()).isEqualTo("NO_ACCOUNT");
        assertThat(get("/api/analyses/" + analysisId).status()).isEqualTo(404);
    }
}
