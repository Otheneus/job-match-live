package com.jobmatch.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import java.time.Duration;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs the real Anthropic SDK client against a local MockWebServer that plays the Claude
 * Messages API. Checks what we send (model, schema, prompt) and how we handle what comes back.
 */
class AnthropicLlmProviderTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private MockWebServer server;
    private AnthropicLlmProvider provider;

    @BeforeEach
    void start() throws Exception {
        server = new MockWebServer();
        server.start();
        String base = server.url("/").toString().replaceAll("/$", "");
        LlmProperties props = new LlmProperties("anthropic", "test-key", "claude-opus-5-5", base, 4000L);
        provider = new AnthropicLlmProvider(props, AnthropicOkHttpClient.builder()
                .apiKey("test-key")
                .baseUrl(base)
                .maxRetries(0)
                .timeout(Duration.ofSeconds(10))
                .build());
    }

    @AfterEach
    void stop() throws Exception {
        server.shutdown();
    }

    /** A Messages API response whose single text block is {@code text}. */
    private static MockResponse message(String text, String stopReason) {
        String body = JSON.writeValueAsString(java.util.Map.of(
                "id", "msg_test_1",
                "type", "message",
                "role", "assistant",
                "model", "claude-opus-5-5",
                "content", java.util.List.of(java.util.Map.of("type", "text", "text", text)),
                "stop_reason", stopReason,
                "usage", java.util.Map.of("input_tokens", 812, "output_tokens", 240)));
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(body);
    }

    @Test
    void sendsStructuredOutputRequestAndParsesAnswer() throws Exception {
        server.enqueue(message(MatchResultParserTest.VALID, "end_turn"));

        MatchResult r = provider.analyze("Backend Engineer at Acme. Java, Kafka.", "Jane: 5 years Java");

        assertThat(r.company()).isEqualTo("Acme");
        assertThat(r.llmScore()).isEqualTo(64);
        assertThat(r.missingSkills()).contains("Kafka");

        RecordedRequest req = server.takeRequest();
        assertThat(req.getPath()).isEqualTo("/v1/messages");
        // The SDK sends the key either as x-api-key or as a Bearer token, depending on version.
        assertThat(req.getHeader("x-api-key") + " " + req.getHeader("Authorization")).contains("test-key");
        JsonNode sent = JSON.readTree(req.getBody().readUtf8());
        assertThat(sent.get("model").asString()).isEqualTo("claude-opus-5-5");
        assertThat(sent.get("max_tokens").asLong()).isEqualTo(4000);
        assertThat(sent.get("system").asString()).contains("technical recruiter");
        assertThat(sent.at("/output_config/effort").asString()).isEqualTo("medium");
        assertThat(sent.at("/output_config/format/type").asString()).isEqualTo("json_schema");
        assertThat(sent.at("/output_config/format/schema/required").toString()).contains("requirements", "score");
        assertThat(sent.at("/messages/0/content").toString()).contains("<job_posting>", "<cv>", "Jane: 5 years Java");
    }

    @Test
    void invalidModelJsonBecomesLlmException() {
        server.enqueue(message("{\"score\": 300}", "end_turn"));
        assertThatThrownBy(() -> provider.analyze("job", "cv"))
                .isInstanceOf(LlmException.class).hasMessageContaining("requirements");
    }

    @Test
    void refusalIsReported() {
        server.enqueue(message("", "refusal"));
        assertThatThrownBy(() -> provider.analyze("job", "cv"))
                .isInstanceOf(LlmException.class).hasMessageContaining("declined");
    }

    @Test
    void truncatedAnswerIsReported() {
        server.enqueue(message("{\"jobTitle\": \"Back", "max_tokens"));
        assertThatThrownBy(() -> provider.analyze("job", "cv"))
                .isInstanceOf(LlmException.class).hasMessageContaining("cut off");
    }

    @Test
    void apiErrorIsWrapped() {
        server.enqueue(new MockResponse().setResponseCode(401).setHeader("Content-Type", "application/json")
                .setBody("{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\",\"message\":\"invalid x-api-key\"}}"));
        assertThatThrownBy(() -> provider.analyze("job", "cv"))
                .isInstanceOf(LlmException.class).hasMessageContaining("401");
    }
}
