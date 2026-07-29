package com.ridakaddir.demoai.joke;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Web adapter for the {@code joke} module: exposes {@code GET /jokes} and
 * delegates joke generation to {@link JokeService}. Errors are translated by
 * {@link JokeExceptionAdvice}.
 */
@RestController
class JokeController {

	// The topic goes straight into the model prompt; cap it so the endpoint
	// can't be used to smuggle arbitrary long prompts to the LLM.
	private static final int MAX_TOPIC_LENGTH = 100;

	private final JokeService jokeService;

	JokeController(JokeService jokeService) {
		this.jokeService = jokeService;
	}

	@GetMapping("/jokes")
	JokeResponse joke(@RequestParam(defaultValue = "software developers") String topic) {
		String trimmedTopic = topic.strip();
		if (trimmedTopic.isEmpty() || trimmedTopic.length() > MAX_TOPIC_LENGTH) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"topic must be 1-%d characters".formatted(MAX_TOPIC_LENGTH));
		}
		return new JokeResponse(this.jokeService.joke(trimmedTopic));
	}

	record JokeResponse(String joke) {
	}
}
