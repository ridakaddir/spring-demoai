package com.ridakaddir.demoai.joke;

import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Service;

/**
 * Application service for the {@code joke} module. Encapsulates the Ollama call
 * (model configured via {@code spring.ai.ollama.chat.model} in application.yml)
 * so the web adapter stays thin. Package-private: internal to the module.
 */
@Service
class JokeService {

	private static final Logger log = LoggerFactory.getLogger(JokeService.class);

	private final ChatClient chatClient;

	private final MeterRegistry meterRegistry;

	JokeService(ChatClient.Builder chatClientBuilder, MeterRegistry meterRegistry) {
		this.chatClient = chatClientBuilder
				.defaultSystem("You are a witty comedian. Reply with a single, short, "
						+ "clean, family-friendly joke and nothing else — no preamble, no explanation.")
				.build();
		this.meterRegistry = meterRegistry;
	}

	String joke(String topic) {
		// These logs fire inside the request's trace context, so the OpenTelemetry
		// Logback appender attaches trace_id/span_id and Loki correlates them to Tempo.
		log.info("Requesting a joke about '{}' from the LLM", topic);
		ChatResponse response = callLlm(topic);
		String joke = (response != null && response.getResult() != null)
				? response.getResult().getOutput().getText()
				: null;
		if (joke == null || joke.isBlank()) {
			throw new JokeGenerationException("The LLM returned no content");
		}
		recordUsage(response, joke);
		return joke;
	}

	private ChatResponse callLlm(String topic) {
		try {
			return this.chatClient.prompt()
					.user("Tell me a joke about %s.".formatted(topic))
					.call()
					.chatResponse();
		}
		catch (RuntimeException ex) {
			throw new JokeGenerationException("The LLM call failed", ex);
		}
	}

	private void recordUsage(ChatResponse response, String joke) {
		Usage usage = response.getMetadata().getUsage();
		int inputTokens = usage.getPromptTokens();
		int outputTokens = usage.getCompletionTokens();
		if (inputTokens == 0 && outputTokens == 0) {
			// All-zero usage (EmptyUsage) means the provider reported no metadata;
			// recording zeros would skew the per-request distributions.
			log.info("LLM returned a joke ({} chars) — no token usage metadata available", joke.length());
			return;
		}
		String model = response.getMetadata().getModel();
		if (model.isEmpty()) {
			model = "unknown";
		}
		recordTokens("input", model, inputTokens);
		recordTokens("output", model, outputTokens);
		log.info("LLM returned a joke ({} chars) — model={} tokens: input={} output={} total={}",
				joke.length(), model, inputTokens, outputTokens, inputTokens + outputTokens);
	}

	// Per-request token distributions. Spring AI's built-in gen_ai.client.token.usage
	// is a plain counter (rates/averages only); these summaries add p50/p95.
	// publishPercentileHistogram (not publishPercentiles) ships histogram buckets so
	// Grafana computes quantiles with histogram_quantile() — client-side percentile
	// gauges cannot be aggregated across instances. The type tag uses input/output to
	// match the gen_ai.* conventions. Registered per call because the model tag is
	// only known from the response; MeterRegistry caches by name+tags, so after the
	// first request this is a map lookup.
	private void recordTokens(String type, String model, int tokens) {
		DistributionSummary.builder("llm.tokens.per.request")
				.description("LLM tokens consumed by a single request")
				.baseUnit("tokens")
				.tag("type", type)
				.tag("model", model)
				.publishPercentileHistogram()
				.register(this.meterRegistry)
				.record(tokens);
	}
}
