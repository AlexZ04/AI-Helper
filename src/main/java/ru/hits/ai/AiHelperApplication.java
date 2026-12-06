package ru.hits.ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

import ru.hits.ai.client.cli.core.CliClient;

import java.util.Arrays;

@SpringBootApplication
@EnableAsync
public class AiHelperApplication {

	public static void main(String[] args) {
		if (args.length > 0 && "--cli".equals(args[0])) {
			System.exit(CliClient.run(Arrays.copyOfRange(args, 1, args.length)));
			return;
		}
		SpringApplication.run(AiHelperApplication.class, args);
	}

}
