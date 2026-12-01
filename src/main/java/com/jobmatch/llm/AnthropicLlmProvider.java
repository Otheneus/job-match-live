package com.jobmatch.llm;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;
import java.time.Duration;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Calls the Claude Messages API with structured output (a JSON schema), then runs the answer
 * through {@link MatchResultParser}. Uses the official Anthropic Java SDK.
 */
public class AnthropicLlmProvider implements LlmProvider {

    private final AnthropicClient client;
    private final LlmProperties props;
    private final OutputConfig outputConfig;

    public AnthropicLlmProvider(LlmProperties props) {
        this(props, AnthropicOkHttpClient.builder()
                .apiKey(props.apiKey())
                .baseUrl(props.baseUrl())
                .timeout(Duration.ofMinutes(3))
                .maxRetries(2)
                .build());
    }

    AnthropicLlmProvider(LlmProperties props, AnthropicClient client) {
        this.props = props;
        this.client = client;
        JsonOutputFormat.Schema.Builder schema = JsonOutputFormat.Schema.builder();
        for (Map.Entry<String, Object> e : MatchPrompt.schema().entrySet()) {
            schema.putAdditionalProperty(e.getKey(), JsonValue.from(e.getValue()));
        }
        this.outputConfig = OutputConfig.builder()
                .effort(OutputConfig.Effort.MEDIUM)
                .format(JsonOutputFormat.builder().schema(schema.build()).build())
                .build();
    }

    @Override public String name() { return "anthropic"; }
    @Override public String model() { return props.model(); }

    @Override
    public MatchResult analyze(String jobText, String cvText) {
        MessageCreateParams params = MessageCreateParams.builder()
                .model(props.model())
                .maxTokens(props.maxTokens())
                .system(MatchPrompt.SYSTEM)
                .outputConfig(outputConfig)
                .addUserMessage(MatchPrompt.userMessage(jobText, cvText))
                .build();

        Message message;
        try {
            message = client.messages().create(params);
        } catch (RateLimitException e) {
            throw new LlmException("Claude API rate limit hit, try again in a minute", e);
        } catch (AnthropicServiceException e) {
            throw new LlmException("Claude API error " + e.statusCode() + ": " + e.getMessage(), e);
        } catch (AnthropicIoException e) {
            throw new LlmException("Could not reach the Claude API: " + e.getMessage(), e);
        }

        StopReason stop = message.stopReason().orElse(null);
        if (StopReason.REFUSAL.equals(stop)) {
            throw new LlmException("Claude declined to analyse this input");
        }
        if (StopReason.MAX_TOKENS.equals(stop)) {
            throw new LlmException("Claude answer was cut off (max_tokens); input may be too long");
        }

        String text = message.content().stream()
                .flatMap(block -> block.text().stream())
                .map(TextBlock::text)
                .collect(Collectors.joining());
        return MatchResultParser.parse(text);
    }
}
