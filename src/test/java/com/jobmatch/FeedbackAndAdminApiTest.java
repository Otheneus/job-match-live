package com.jobmatch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class FeedbackAndAdminApiTest extends ApiTestBase {

    @Test
    void feedbackIsStoredAndShownToAdmin() {
        Resp f = post("/api/feedback", Map.of("rating", 4, "message", "Missing skills list is great, add PDF upload", "page", "analyze"));
        assertThat(f.status()).isEqualTo(201);

        Resp bad = post("/api/feedback", Map.of("rating", 9, "message", "x"));
        assertThat(bad.status()).isEqualTo(400);
        assertThat(post("/api/feedback", Map.of("message", " ")).status()).isEqualTo(400);

        String admin = signup(ADMIN_EMAIL);
        Resp list = callAs(admin, "GET", "/api/admin/feedback", null);
        assertThat(list.status()).isEqualTo(200);
        boolean found = false;
        for (JsonNode n : list.body()) {
            found |= n.get("message").asString().equals("Missing skills list is great, add PDF upload")
                    && n.get("rating").asInt() == 4 && n.get("page").asString().equals("analyze");
        }
        assertThat(found).isTrue();
    }

    @Test
    void adminStatsCountEvents() {
        post("/api/analyses", Map.of("jobText", JOB, "cvText", CV));
        post("/api/applications", Map.of("company", "StatCo", "role", "Dev"));
        get("/api/me");

        String admin = signup(ADMIN_EMAIL);
        Resp s = callAs(admin, "GET", "/api/admin/stats", null);
        assertThat(s.status()).isEqualTo(200);
        JsonNode b = s.body();
        assertThat(b.get("totalUsers").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(b.get("signups").get("d1").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(b.get("analyses").get("d7").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(b.get("applications").get("d30").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(b.get("activeUsers").get("d1").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(b.get("daily").size()).isEqualTo(30);
        JsonNode today = b.get("daily").get(29);
        assertThat(today.get("signups").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(today.get("analyses").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(today.get("activeUsers").asLong()).isGreaterThanOrEqualTo(2);

        Resp me = callAs(admin, "GET", "/api/me", null);
        assertThat(me.body().get("admin").asBoolean()).isTrue();
    }

    @Test
    void nonAdminIsForbidden() {
        Resp r = get("/api/admin/stats");
        assertThat(r.status()).isEqualTo(403);
        assertThat(r.reason()).isEqualTo("NOT_ADMIN");
        assertThat(get("/api/admin/feedback").status()).isEqualTo(403);
    }

    @Test
    void clientErrorsAreCounted() {
        assertThat(post("/api/client-errors", Map.of("message", "TypeError: x is undefined")).status()).isEqualTo(202);
        String admin = signup(ADMIN_EMAIL);
        Resp s = callAs(admin, "GET", "/api/admin/stats", null);
        assertThat(s.body().get("clientErrors").get("d1").asLong()).isGreaterThanOrEqualTo(1);
        boolean found = false;
        for (JsonNode e : s.body().get("recentErrors")) found |= e.get("detail").asString().contains("x is undefined");
        assertThat(found).isTrue();
    }
}
