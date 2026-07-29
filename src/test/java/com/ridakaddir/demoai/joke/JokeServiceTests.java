package com.ridakaddir.demoai.joke;

import java.util.List;

import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * Unit tests for {@link JokeService}: response handling and token metrics,
 * against a stubbed {@link ChatModel} — no Ollama required.
 */
class JokeServiceTests {

	private static final String JOKE = "Why do programmers prefer dark mode? Because light attracts bugs.";

	private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

	@Test
	void returnsJokeAndRecordsTokenHistograms() {
		ChatResponseMetadata metadata = ChatResponseMetadata.builder()
				.model("llama3.2")
				.usage(new DefaultUsage(61, 13))
				.build();
		JokeService service = jokeService(prompt -> response(JOKE, metadata));

		assertThat(service.joke("software developers")).isEqualTo(JOKE);

		assertThat(tokensRecorded("input")).isEqualTo(61);
		assertThat(tokensRecorded("output")).isEqualTo(13);
	}

	@Test
	void missingUsageMetadataStillReturnsJokeWithoutRecording() {
		JokeService service = jokeService(prompt -> response(JOKE, ChatResponseMetadata.builder().build()));

		assertThat(service.joke("software developers")).isEqualTo(JOKE);

		assertThat(this.meterRegistry.find("llm.tokens.per.request").summaries()).isEmpty();
	}

	@Test
	void emptyLlmResponseThrows() {
		JokeService service = jokeService(prompt -> new ChatResponse(List.of()));

		assertThatExceptionOfType(JokeGenerationException.class)
				.isThrownBy(() -> service.joke("software developers"));
	}

	@Test
	void llmFailureIsWrappedInJokeGenerationException() {
		IllegalStateException failure = new IllegalStateException("connection refused");
		JokeService service = jokeService(prompt -> {
			throw failure;
		});

		assertThatExceptionOfType(JokeGenerationException.class)
				.isThrownBy(() -> service.joke("software developers"))
				.withRootCauseInstanceOf(IllegalStateException.class);
	}

	private JokeService jokeService(ChatModel chatModel) {
		return new JokeService(ChatClient.builder(chatModel), this.meterRegistry);
	}

	private static ChatResponse response(String text, ChatResponseMetadata metadata) {
		return new ChatResponse(List.of(new Generation(new AssistantMessage(text))), metadata);
	}

	private double tokensRecorded(String type) {
		DistributionSummary summary = this.meterRegistry.find("llm.tokens.per.request")
				.tag("type", type)
				.tag("model", "llama3.2")
				.summary();
		assertThat(summary).isNotNull();
		return summary.totalAmount();
	}
}
