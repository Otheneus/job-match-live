package com.jobmatch.llm;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Picks the provider at startup. No key means the fake provider, so the app always runs. */
@Configuration
public class LlmConfig {

    private static final Logger log = LoggerFactory.getLogger(LlmConfig.class);

    @Bean
    LlmProvider llmProvider(LlmProperties props) {
        boolean useAnthropic = switch (props.provider().toLowerCase()) {
            case "anthropic" -> true;
            case "fake" -> false;
            default -> props.hasApiKey();
        };
        if (useAnthropic) {
            if (!props.hasApiKey()) {
                throw new IllegalStateException("app.llm.provider=anthropic needs ANTHROPIC_API_KEY");
            }
            log.info("LLM provider: Anthropic, model {}", props.model());
            return new AnthropicLlmProvider(props);
        }
        log.info("LLM provider: fake (deterministic keyword matcher). Set ANTHROPIC_API_KEY to use Claude.");
        return new FakeLlmProvider();
    }
}
