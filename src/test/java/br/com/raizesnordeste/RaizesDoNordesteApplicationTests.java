package br.com.raizesnordeste;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Sobe a aplicação contra um PostgreSQL real. Ignorado quando não há Docker. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class RaizesDoNordesteApplicationTests {

	@Test
	void contextLoads() {
	}

}
