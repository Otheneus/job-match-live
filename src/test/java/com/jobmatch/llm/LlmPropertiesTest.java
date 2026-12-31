package com.jobmatch.llm;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LlmPropertiesTest {

    @Test
    void toStringNeverContainsTheApiKey() {
        LlmProperties props = new LlmProperties("anthropic", "sk-ant-secret-value", null, null, null);
        assertThat(props.toString()).doesNotContain("sk-ant-secret-value").contains("apiKey=***");
        assertThat(new LlmProperties(null, "", null, null, null).toString()).contains("apiKey=<none>");
    }
}
