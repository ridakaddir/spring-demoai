package com.ridakaddir.demoai.joke;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Error handling for the {@code joke} module's web adapter, kept out of
 * {@link JokeController} so the controller stays a thin mapping layer.
 * Scoped to the module's controllers; package-private: internal to the module.
 */
@RestControllerAdvice(assignableTypes = JokeController.class)
class JokeExceptionAdvice {

	private static final Logger log = LoggerFactory.getLogger(JokeExceptionAdvice.class);

	@ExceptionHandler(JokeGenerationException.class)
	ProblemDetail onJokeGenerationFailure(JokeGenerationException ex) {
		log.error("Joke generation failed", ex);
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
				"The LLM did not return a joke; please try again.");
	}
}
