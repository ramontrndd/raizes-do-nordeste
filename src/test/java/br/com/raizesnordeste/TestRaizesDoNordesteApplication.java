package br.com.raizesnordeste;

import org.springframework.boot.SpringApplication;

public class TestRaizesDoNordesteApplication {

	public static void main(String[] args) {
		SpringApplication.from(RaizesDoNordesteApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
