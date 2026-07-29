package com.ridakaddir.demoai.joke;

import java.util.List;

import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end test through the full Spring context — controller, advice,
 * {@link JokeService}, real {@code ChatClient} advisor chain, and Micrometer —
 * with only the outermost {@link ChatModel} stubbed, so Ollama is not needed
 * (the model-pull-at-startup is disabled for the same reason). Postgres comes
 * from a throwaway Testcontainers instance, not the compose stack.
 */
@SpringBootTest(properties = "spring.ai.ollama.init.pull-model-strategy=never")
@AutoConfigureMockMvc
@Testcontainers
class JokeIntegrationTests {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:latest");

	private static final String JOKE = "Why do Java developers wear glasses? Because they don't C#.";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MeterRegistry meterRegistry;

	@MockitoBean
	private ChatModel chatModel;

	@BeforeEach
	void stubChatOptions() {
		// DefaultChatClient reads the model's options before calling it; the
		// mock nulls out that interface default method, so restore it.
		given(this.chatModel.getOptions()).willReturn(ChatOptions.builder().build());
	}

	@Test
	void jokeRequestFlowsThroughChatClientAndRecordsMetrics() throws Exception {
		ChatResponseMetadata metadata = ChatResponseMetadata.builder()
				.model("llama3.2")
				.usage(new DefaultUsage(61, 13))
				.build();
		ChatResponse response = new ChatResponse(
				List.of(new Generation(new AssistantMessage(JOKE))), metadata);
		given(this.chatModel.call(ArgumentMatchers.any(Prompt.class))).willReturn(response);

		this.mockMvc.perform(get("/jokes").param("topic", "java"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.joke").value(JOKE));

		assertThat(this.meterRegistry.find("llm.tokens.per.request")
				.tag("type", "input")
				.tag("model", "llama3.2")
				.summary()).isNotNull();
	}

	@Test
	void llmFailureSurfacesAsBadGatewayProblemDetail() throws Exception {
		given(this.chatModel.call(ArgumentMatchers.any(Prompt.class)))
				.willThrow(new IllegalStateException("ollama is down"));

		this.mockMvc.perform(get("/jokes"))
				.andExpect(status().isBadGateway())
				.andExpect(jsonPath("$.status").value(502));
	}
}
