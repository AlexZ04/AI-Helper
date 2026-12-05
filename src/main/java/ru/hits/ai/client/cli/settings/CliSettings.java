package ru.hits.ai.client.cli.settings;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Data
@Component
@Validated
@ConfigurationProperties(prefix = "ai-helper.cli")
public class CliSettings {

    private boolean enabled;

    private String ansi;

    @NotBlank
    private String historyFile;

    @NotBlank
    private String outputDirectory;
}
