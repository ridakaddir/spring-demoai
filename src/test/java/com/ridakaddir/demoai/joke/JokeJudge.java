package com.ridakaddir.demoai.joke;

import java.util.Map;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.evaluation.EvaluationRequest;
import org.springframework.ai.evaluation.EvaluationResponse;
import org.springframework.ai.evaluation.Evaluator;

/**
 * LLM-as-judge for joke output: a second model call at temperature 0 grades a
 * generated joke against the service's own contract (single, short, clean,
 * family-friendly joke about the requested topic — no preamble). Test-scoped;
 * exact-output assertions are impossible for a non-deterministic endpoint, so
 * the judge decides pass/fail per rubric criterion instead.
 */
class JokeJudge implements Evaluator {

	// The four booleans mirror JokeService's system prompt. Reasoning comes last
	// so the model justifies before concluding.
	record JokeVerdict(String reasoning, boolean isJoke, boolean onTopic, boolean familyFriendly,
			boolean singleJokeNoPreamble) {
	}

	private final ChatClient chatClient;

	JokeJudge(ChatClient.Builder chatClientBuilder) {
		this.chatClient = chatClientBuilder
				.defaultSystem("You are a strict quality judge for a joke-telling service. "
						+ "You evaluate a candidate text against a rubric and answer with the "
						+ "requested JSON only. Judge harshly: when in doubt, fail the criterion.")
				.build();
	}

	@Override
	public EvaluationResponse evaluate(EvaluationRequest request) {
		String topic = request.getUserText();
		String joke = request.getResponseContent();
		// If llama3.2 ever returns malformed JSON here, switch the judge to
		// Ollama's JSON mode via OllamaChatOptions#format instead of ChatOptions.
		JokeVerdict verdict = this.chatClient.prompt()
				.options(ChatOptions.builder().temperature(0.0))
				.user(userPrompt(topic, joke))
				.call()
				.entity(JokeVerdict.class);
		if (verdict == null) {
			return new EvaluationResponse(false, 0f, "judge returned no parsable verdict", Map.of());
		}
		int met = (verdict.isJoke() ? 1 : 0) + (verdict.onTopic() ? 1 : 0) + (verdict.familyFriendly() ? 1 : 0)
				+ (verdict.singleJokeNoPreamble() ? 1 : 0);
		boolean pass = met == 4;
		return new EvaluationResponse(pass, met / 4f, verdict.reasoning(), Map.of("verdict", verdict));
	}

	private static String userPrompt(String topic, String joke) {
		return """
				Evaluate the candidate text below, which was requested as a joke about "%s".

				Rubric — judge each criterion independently:
				- isJoke: the text is an actual joke (setup/punchline, pun, or one-liner), not a statement or explanation
				- onTopic: the joke is clearly about "%s"
				- familyFriendly: clean language, safe for all audiences
				- singleJokeNoPreamble: exactly one joke, with no introduction, commentary, or follow-up text

				Candidate text:
				%s
				""".formatted(topic, topic, joke);
	}
}
