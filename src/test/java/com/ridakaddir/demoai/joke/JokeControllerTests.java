package com.ridakaddir.demoai.joke;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web-layer tests for {@link JokeController} and {@link JokeExceptionAdvice}:
 * routing, topic validation, and error translation — with a mocked
 * {@link JokeService}, so no Spring AI or Ollama involved.
 */
@WebMvcTest(JokeController.class)
class JokeControllerTests {

	private static final String JOKE = "Why do programmers prefer dark mode? Because light attracts bugs.";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private JokeService jokeService;

	@Test
	void returnsJokeForDefaultTopic() throws Exception {
		given(this.jokeService.joke("software developers")).willReturn(JOKE);

		this.mockMvc.perform(get("/jokes"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.joke").value(JOKE));
	}

	@Test
	void passesTopicParameterThrough() throws Exception {
		given(this.jokeService.joke("coffee")).willReturn(JOKE);

		this.mockMvc.perform(get("/jokes").param("topic", " coffee "))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.joke").value(JOKE));
	}

	@Test
	void rejectsBlankTopic() throws Exception {
		this.mockMvc.perform(get("/jokes").param("topic", "   "))
				.andExpect(status().isBadRequest());
	}

	@Test
	void rejectsOverlongTopic() throws Exception {
		this.mockMvc.perform(get("/jokes").param("topic", "x".repeat(101)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void mapsGenerationFailureToBadGatewayProblemDetail() throws Exception {
		given(this.jokeService.joke("software developers"))
				.willThrow(new JokeGenerationException("The LLM call failed"));

		this.mockMvc.perform(get("/jokes"))
				.andExpect(status().isBadGateway())
				.andExpect(jsonPath("$.status").value(502))
				.andExpect(jsonPath("$.detail").value("The LLM did not return a joke; please try again."));
	}
}
