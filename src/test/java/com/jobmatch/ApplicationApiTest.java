package com.jobmatch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class ApplicationApiTest extends ApiTestBase {

    private long create(String company, String role) {
        Resp r = post("/api/applications", Map.of("company", company, "role", role,
                "link", "https://jobs.example.com/1", "notes", "referral from Bob"));
        assertThat(r.status()).isEqualTo(201);
        return r.body().get("id").asLong();
    }

    @Test
    void createDefaultsToAppliedWithHistory() {
        long id = create("Acme", "Backend Engineer");

        Resp r = get("/api/applications/" + id);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().get("status").asString()).isEqualTo("APPLIED");
        assertThat(r.body().get("link").asString()).isEqualTo("https://jobs.example.com/1");
        assertThat(r.body().get("history").size()).isEqualTo(1);
        assertThat(r.body().get("history").get(0).get("to").asString()).isEqualTo("APPLIED");
    }

    @Test
    void statusMovesAreRecordedInOrder() {
        long id = create("Globex", "Java Developer");

        assertThat(patch("/api/applications/" + id + "/status", Map.of("status", "TEST", "note", "Take-home task")).status())
                .isEqualTo(200);
        Resp r = patch("/api/applications/" + id + "/status", Map.of("status", "INTERVIEW"));
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().get("status").asString()).isEqualTo("INTERVIEW");

        List<String> steps = new ArrayList<>();
        for (JsonNode h : r.body().get("history")) steps.add(h.get("from").asString("") + ">" + h.get("to").asString());
        assertThat(steps).containsExactly(">APPLIED", "APPLIED>TEST", "TEST>INTERVIEW");
        assertThat(r.body().get("history").get(1).get("note").asString()).isEqualTo("Take-home task");
        assertThat(r.body().get("statusChangedAt").asString()).isNotBlank();
    }

    @Test
    void sameStatusIsAConflict() {
        long id = create("Initech", "Engineer");
        Resp r = patch("/api/applications/" + id + "/status", Map.of("status", "APPLIED"));
        assertThat(r.status()).isEqualTo(409);
        assertThat(r.reason()).isEqualTo("STATUS_UNCHANGED");
    }

    @Test
    void filterByStatus() {
        long a = create("FilterCo", "A");
        long b = create("FilterCo", "B");
        patch("/api/applications/" + b + "/status", Map.of("status", "REJECTED"));

        Resp rejected = get("/api/applications?status=REJECTED");
        assertThat(rejected.status()).isEqualTo(200);
        List<Long> ids = new ArrayList<>();
        for (JsonNode n : rejected.body()) {
            assertThat(n.get("status").asString()).isEqualTo("REJECTED");
            ids.add(n.get("id").asLong());
        }
        assertThat(ids).contains(b).doesNotContain(a);

        Resp bad = get("/api/applications?status=DREAMING");
        assertThat(bad.status()).isEqualTo(400);
    }

    @Test
    void updateLinksAnalysisAndDeleteWorks() {
        long analysisId = post("/api/analyses", Map.of("jobText", JOB, "cvText", CV)).body().get("id").asLong();
        long id = create("Umbrella", "Dev");

        Map<String, Object> body = new HashMap<>();
        body.put("company", "Umbrella Corp");
        body.put("role", "Backend Dev");
        body.put("link", "");
        body.put("notes", "updated");
        body.put("analysisId", analysisId);
        Resp r = put("/api/applications/" + id, body);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().get("company").asString()).isEqualTo("Umbrella Corp");
        assertThat(r.body().get("analysisId").asLong()).isEqualTo(analysisId);
        assertThat(r.body().get("analysisScore").asInt()).isBetween(0, 100);
        assertThat(r.body().get("link").isNull()).isTrue();

        // Deleting the analysis keeps the application, just unlinks it.
        assertThat(delete("/api/analyses/" + analysisId).status()).isEqualTo(204);
        assertThat(get("/api/applications/" + id).body().get("analysisId").isNull()).isTrue();

        assertThat(delete("/api/applications/" + id).status()).isEqualTo(204);
        assertThat(get("/api/applications/" + id).status()).isEqualTo(404);
    }

    @Test
    void validationErrors() {
        Resp missing = post("/api/applications", Map.of("company", "", "role", "x"));
        assertThat(missing.status()).isEqualTo(400);

        Resp badLink = post("/api/applications", Map.of("company", "X", "role", "Y", "link", "javascript:alert(1)"));
        assertThat(badLink.status()).isEqualTo(400);

        Resp unknownAnalysis = post("/api/applications", Map.of("company", "X", "role", "Y", "analysisId", 987654));
        assertThat(unknownAnalysis.status()).isEqualTo(400);
        assertThat(unknownAnalysis.reason()).isEqualTo("UNKNOWN_ANALYSIS");

        Resp noStatus = patch("/api/applications/1/status", Map.of("note", "x"));
        assertThat(noStatus.status()).isEqualTo(400);
    }

    @Test
    void statsCountPerStatus() {
        long id = create("StatsCo", "Role");
        patch("/api/applications/" + id + "/status", Map.of("status", "OFFER"));
        Resp r = get("/api/applications/stats");
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().get("byStatus").get("OFFER").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(r.body().get("total").asLong()).isGreaterThanOrEqualTo(1);
    }
}
