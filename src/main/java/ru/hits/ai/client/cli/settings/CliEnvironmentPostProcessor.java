package ru.hits.ai.client.cli.settings;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.util.Map;

/**
 * Применяет настройки запуска CLI до создания контекста Spring.
 */
@Order(ConfigDataEnvironmentPostProcessor.ORDER + 1)
public class CliEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!environment.getProperty("ai-helper.cli.enabled", Boolean.class, false)) {
            return;
        }

        var defaults = new MapPropertySource("cliMode", Map.of(
                "spring.main.web-application-type", "none",
                "spring.main.banner-mode", "off",
                "ai-helper.telegram.enabled", false,
                "ai-helper.scheduler.enabled", false,
                "logging.level.root", "warn"));
        environment.getPropertySources().addAfter(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, defaults);
    }
}
