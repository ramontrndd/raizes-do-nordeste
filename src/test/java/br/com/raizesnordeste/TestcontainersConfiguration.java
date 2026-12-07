package br.com.raizesnordeste;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

	@Bean
	@ServiceConnection
	public PostgreSQLContainer postgresContainer() {
		// Mesma versão usada no docker-compose.yml
		return new PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine"));
	}

	// Relógio fixo (07/12/2026 12:00 em Brasília): unidades abertas e fora da época junina
	@Bean
	@Primary
	public Clock relogioTeste() {
		return Clock.fixed(Instant.parse("2026-12-07T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
	}

}
