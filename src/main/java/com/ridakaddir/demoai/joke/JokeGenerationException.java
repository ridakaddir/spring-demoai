package com.ridakaddir.demoai.joke;

/**
 * The LLM call failed or produced no usable content. Mapped to HTTP 502 by
 * {@link JokeController} so upstream failures surface as a clean ProblemDetail
 * instead of a stack-trace 500. Package-private: internal to the module.
 */
class JokeGenerationException extends RuntimeException {

	JokeGenerationException(String message) {
		super(message);
	}

	JokeGenerationException(String message, Throwable cause) {
		super(message, cause);
	}
}
