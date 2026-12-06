package ru.hits.ai.client.cli.settings;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * Хранит параметры запуска CLI, истории команд и каталога для вложений.
 */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "ai-helper.cli")
public class CliSettings {

    private boolean enabled;

    @Min(1)
    @Max(65535)
    private int port = 8087;

    private String ansi;

    @NotBlank
    private String historyFile;

    @NotBlank
    private String outputDirectory;
}
