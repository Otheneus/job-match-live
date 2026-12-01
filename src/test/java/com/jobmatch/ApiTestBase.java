package com.jobmatch;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Boots the whole app on a random port against Testcontainers PostgreSQL and talks to it over
 * real HTTP. The LLM is forced to the deterministic fake provider, so no API key is needed.
 * Every test signs up its own fresh user, and get/post/... send that user's token.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.llm.provider=fake",
                "app.admin-emails=" + ApiTestBase.ADMIN_EMAIL,
                "app.limits.user-daily=1000",
                "app.limits.user-per-minute=1000",
                "app.limits.global-daily=0",
                "app.limits.signups-per-ip-hourly=0",
                "app.limits.failed-logins-per-ip-hourly=0"
        })
@Import(TestcontainersConfig.class)
public abstract class ApiTestBase {

    protected static final String ADMIN_EMAIL = "admin@test.local";
    protected static final String PASSWORD = "correct horse battery";

    protected static final JsonMapper JSON = JsonMapper.builder().build();
    protected static final HttpClient HTTP = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    protected static final String JOB = """
            Senior Backend Engineer - Acme Corp
            Requirements:
            - 3+ years of Java and Spring Boot
            - PostgreSQL and REST APIs
            - Docker
            Nice to have: Kubernetes, React
            """;

    protected static final String CV = """
            Jane Doe - Backend Developer
            4 years building services in Java with Spring Boot.
            Designed REST APIs backed by PostgreSQL.
            Built a dashboard in React.
            """;

    @Value("${local.server.port}")
    protected int port;

    /** Token of the user this test acts as; null means no Authorization header. */
    protected String token;

    @BeforeEach
    void signUpFreshUser() {
        token = signup(uniqueEmail());
    }

    protected static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@test.local";
    }

    /** Signs up (or logs in, if the account exists) and returns the JWT. */
    protected String signup(String email) {
        Resp r = callAs(null, "POST", "/api/auth/signup", Map.of("email", email, "password", PASSWORD));
        if (r.status() == 409) {
            r = callAs(null, "POST", "/api/auth/login", Map.of("email", email, "password", PASSWORD));
        }
        if (r.status() != 201 && r.status() != 200) throw new IllegalStateException("auth failed: " + r);
        return r.body().get("token").asString();
    }

    protected record Resp(int status, JsonNode body) {
        public String reason() {
            return body != null && body.has("reason") ? body.get("reason").asString() : null;
        }
    }

    protected Resp callAs(String bearer, String method, String path, Object body) {
        try {
            String json = body == null ? null : body instanceof String s ? s : JSON.writeValueAsString(body);
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                    .timeout(Duration.ofSeconds(60))
                    .method(method, json == null ? HttpRequest.BodyPublishers.noBody()
                            : HttpRequest.BodyPublishers.ofString(json));
            if (json != null) b.header("Content-Type", "application/json");
            if (bearer != null) b.header("Authorization", "Bearer " + bearer);
            HttpResponse<String> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
            JsonNode node = r.body() == null || r.body().isBlank() ? null : JSON.readTree(r.body());
            return new Resp(r.statusCode(), node);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    protected Resp call(String method, String path, Object body) { return callAs(token, method, path, body); }
    protected Resp get(String path) { return call("GET", path, null); }
    protected Resp post(String path, Object body) { return call("POST", path, body); }
    protected Resp put(String path, Object body) { return call("PUT", path, body); }
    protected Resp patch(String path, Object body) { return call("PATCH", path, body); }
    protected Resp delete(String path) { return call("DELETE", path, null); }
}
