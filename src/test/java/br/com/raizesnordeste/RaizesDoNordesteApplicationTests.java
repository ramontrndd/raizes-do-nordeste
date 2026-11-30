package br.com.raizesnordeste;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Sobe o contexto completo contra um PostgreSQL real (Testcontainers),
 * validando configuração, migrations do Liquibase e mapeamentos JPA.
 * É ignorado automaticamente quando o Docker não está disponível.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class RaizesDoNordesteApplicationTests {

	@Test
	void contextLoads() {
	}

}
