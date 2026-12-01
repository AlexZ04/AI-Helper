package ru.hits.ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

import java.util.Arrays;

@SpringBootApplication
@EnableAsync
public class AiHelperApplication {

	private static final String CLI_ARGUMENT = "--cli";
	private static final String CLI_PROFILE = "cli";

	public static void main(String[] args) {
		SpringApplication application = new SpringApplication(AiHelperApplication.class);
		String[] applicationArgs = Arrays.stream(args)
				.filter(arg -> !CLI_ARGUMENT.equals(arg))
				.toArray(String[]::new);
		if (applicationArgs.length != args.length) {
			application.setAdditionalProfiles(CLI_PROFILE);
		}
		application.run(applicationArgs);
	}

}
