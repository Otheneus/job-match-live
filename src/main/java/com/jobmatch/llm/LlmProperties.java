package com.jobmatch.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param provider  "auto" (Anthropic when an API key is set, otherwise fake), "anthropic" or "fake"
 * @param apiKey    Anthropic API key, normally from the ANTHROPIC_API_KEY env var
 * @param model     Claude model id
 * @param baseUrl   API base URL; tests point this at a local stub server
 * @param maxTokens output cap for one analysis
 */
@ConfigurationProperties("app.llm")
public record LlmProperties(String provider, String apiKey, String model, String baseUrl, Long maxTokens) {

    public LlmProperties {
        if (provider == null || provider.isBlank()) provider = "auto";
        if (model == null || model.isBlank()) model = "claude-opus-5-5";
        if (baseUrl == null || baseUrl.isBlank()) baseUrl = "https://api.anthropic.com";
        if (maxTokens == null) maxTokens = 16000L;
    }

    public boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** Never print the key: a record's default toString() would include it in any log line. */
    @Override
    public String toString() {
        return "LlmProperties[provider=" + provider + ", apiKey=" + (hasApiKey() ? "***" : "<none>")
                + ", model=" + model + ", baseUrl=" + baseUrl + ", maxTokens=" + maxTokens + "]";
    }
}
