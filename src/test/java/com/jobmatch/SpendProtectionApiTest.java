package com.jobmatch;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.Map;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

/**
 * Uses the real Anthropic client against a fake Claude API that always refuses the request (HTTP 400),
 * to check what protects spend once a key is configured: a failed call gives a clear 502 and still
 * uses quota, and the per-minute limit stops bursts.
 */
@TestPropertySource(properties = {
        "app.limits.user-daily=100",
        "app.limits.user-per-minute=2",
        "app.limits.global-daily=100"
})
class SpendProtectionApiTest extends ApiTestBase {

    static final MockWebServer claude = startServer();

    static MockWebServer startServer() {
        MockWebServer s = new MockWebServer();
        try { s.start(); } catch (IOException e) { throw new IllegalStateException(e); }
        return s;
    }

    @DynamicPropertySource
    static void claudeApi(DynamicPropertyRegistry r) {
        r.add("app.llm.provider", () -> "anthropic");
        r.add("app.llm.api-key", () -> "test-key-not-real");
        r.add("app.llm.base-url", () -> claude.url("/").toString());
    }

    @AfterAll
    static void stop() throws IOException { claude.shutdown(); }

    private Resp analyze() {
        return callAs(token, "POST", "/api/analyses", Map.of("jobText", JOB, "cvText", CV));
    }

    private static MockResponse refused() {
        return new MockResponse().setResponseCode(400).setHeader("Content-Type", "application/json")
                .setBody("{\"type\":\"error\",\"error\":{\"type\":\"invalid_request_error\",\"message\":\"refused by test\"}}");
    }

    @Test
    void failedClaudeCallsGiveAClearErrorAndStillCountTowardsTheLimit() {
        claude.enqueue(refused());
        claude.enqueue(refused());

        Resp first = analyze();
        assertThat(first.status()).isEqualTo(502);
        assertThat(first.reason()).isEqualTo("LLM_ERROR");
        assertThat(first.body().get("detail").asString()).contains("Claude API error 400");
        assertThat(get("/api/me").body().get("analysesLeftToday").asInt()).isEqualTo(99);

        assertThat(analyze().status()).isEqualTo(502);

        // Third request inside a minute: blocked before any call to Claude is made.
        int callsBefore = claude.getRequestCount();
        Resp third = analyze();
        assertThat(third.status()).isEqualTo(429);
        assertThat(third.reason()).isEqualTo("RATE_LIMITED");
        assertThat(claude.getRequestCount()).isEqualTo(callsBefore);
    }
}
