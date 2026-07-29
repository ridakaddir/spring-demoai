package com.ridakaddir.demoai;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Boots the full application context. Postgres comes from a throwaway
 * Testcontainers instance (Boot disables Docker Compose support in tests), and
 * the Ollama model pull at startup is disabled so no LLM needs to be running.
 */
@SpringBootTest(properties = "spring.ai.ollama.init.pull-model-strategy=never")
@Testcontainers
class DemoaiApplicationTests {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:latest");

	@Test
	void contextLoads() {
	}

}
