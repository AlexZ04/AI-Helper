package ru.hits.ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

import java.util.Arrays;

@SpringBootApplication
@EnableAsync
public class AiHelperApplication {

	public static void main(String[] args) {
		String[] applicationArgs = Arrays.stream(args)
				.map(arg -> "--cli".equals(arg) ? "--ai-helper.cli.enabled=true" : arg)
				.toArray(String[]::new);
		SpringApplication.run(AiHelperApplication.class, applicationArgs);
	}

}
