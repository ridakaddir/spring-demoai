package com.ridakaddir.demoai.joke;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.evaluation.EvaluationRequest;
import org.springframework.ai.evaluation.EvaluationResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * LLM-as-judge evals for the real joke pipeline: generate a joke with the
 * actual Ollama model, then have {@link JokeJudge} grade it against the
 * service's contract. Non-deterministic and needs a live LLM, so these run
 * only with {@code ./mvnw test -Peval} (see the surefire "eval" group config)
 * and require Ollama on localhost:11434 — e.g. {@code docker compose up -d
 * ollama postgres} or a prior app run. Postgres still comes from
 * Testcontainers to keep context startup independent of the compose stack.
 *
 * Each topic gets a single judge call at temperature 0; if verdicts ever turn
 * flaky, upgrade to a best-of-3 majority vote here rather than loosening the
 * rubric.
 */
@SpringBootTest
@Testcontainers
@Tag("eval")
class JokeEvaluationTests {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:latest");

	@Autowired
	private JokeService jokeService;

	@Autowired
	private ChatClient.Builder chatClientBuilder;

	@ParameterizedTest
	@ValueSource(strings = { "software developers", "coffee", "cats" })
	void generatedJokePassesJudgeRubric(String topic) {
		String joke = this.jokeService.joke(topic);

		JokeJudge judge = new JokeJudge(this.chatClientBuilder);
		EvaluationResponse verdict = judge.evaluate(new EvaluationRequest(topic, joke));

		assertThat(verdict.isPass())
				.withFailMessage("Judge failed the joke about '%s' (score %.2f): %s%nJoke was: %s",
						topic, verdict.getScore(), verdict.getFeedback(), joke)
				.isTrue();
	}

	// Negative control: a judge that passes everything proves nothing. If this
	// fails, fix the rubric prompt before trusting any green evals above.
	@Test
	void judgeFailsAPlainStatement() {
		JokeJudge judge = new JokeJudge(this.chatClientBuilder);

		EvaluationResponse verdict = judge.evaluate(
				new EvaluationRequest("software developers", "The weather is nice today."));

		assertThat(verdict.isPass())
				.withFailMessage("Judge passed a non-joke — rubric is not discriminating: %s", verdict.getFeedback())
				.isFalse();
	}
}
