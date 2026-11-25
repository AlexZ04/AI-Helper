package ru.hits.ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class AiHelperApplication {

	public static void main(String[] args) {
		SpringApplication.run(AiHelperApplication.class, args);
	}

}
