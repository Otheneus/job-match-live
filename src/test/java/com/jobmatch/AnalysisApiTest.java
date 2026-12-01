package com.jobmatch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class AnalysisApiTest extends ApiTestBase {

    @Test
    void analyzeStoresAndReturnsTheMatch() {
        Resp r = post("/api/analyses", Map.of("jobText", JOB, "cvText", CV));

        assertThat(r.status()).isEqualTo(201);
        JsonNode b = r.body();
        long id = b.get("id").asLong();
        assertThat(b.get("provider").asString()).isEqualTo("fake");
        assertThat(b.get("jobTitle").asString()).isEqualTo("Senior Backend Engineer - Acme Corp");
        assertThat(b.get("score").asInt()).isBetween(0, 100);

        List<String> missing = new ArrayList<>();
        b.get("missingSkills").forEach(n -> missing.add(n.asString()));
        assertThat(missing).containsExactly("Docker", "Kubernetes");
        assertThat(b.get("suggestions").size()).isGreaterThan(0);

        // Stored: shows up in the list and can be read back.
        Resp list = get("/api/analyses");
        assertThat(list.status()).isEqualTo(200);
        boolean listed = false;
        for (JsonNode n : list.body()) listed |= n.get("id").asLong() == id;
        assertThat(listed).isTrue();

        Resp one = get("/api/analyses/" + id);
        assertThat(one.status()).isEqualTo(200);
        assertThat(one.body().get("requirements").size()).isEqualTo(b.get("requirements").size());
        assertThat(one.body().get("cvText").asString()).contains("Jane Doe");
    }

    @Test
    void blankOrShortInputIsRejectedWithProblemDetail() {
        Resp r = post("/api/analyses", Map.of("jobText", "short", "cvText", ""));
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.body().get("status").asInt()).isEqualTo(400);
        assertThat(r.body().has("detail")).isTrue();
    }

    @Test
    void unknownAnalysisIs404() {
        Resp r = get("/api/analyses/999999");
        assertThat(r.status()).isEqualTo(404);
        assertThat(r.reason()).isEqualTo("NOT_FOUND");
    }

    @Test
    void deleteRemovesAnalysis() {
        long id = post("/api/analyses", Map.of("jobText", JOB, "cvText", CV)).body().get("id").asLong();
        assertThat(delete("/api/analyses/" + id).status()).isEqualTo(204);
        assertThat(get("/api/analyses/" + id).status()).isEqualTo(404);
    }

    @Test
    void llmInfoShowsFakeProvider() {
        Resp r = get("/api/llm");
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().get("provider").asString()).isEqualTo("fake");
    }

    @Test
    void openApiDocsAreServed() {
        Resp r = get("/v3/api-docs");
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().get("paths").has("/api/analyses")).isTrue();
        assertThat(r.body().get("paths").has("/api/applications/{id}/status")).isTrue();
    }
}
