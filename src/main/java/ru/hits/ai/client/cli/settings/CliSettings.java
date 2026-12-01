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

    public static final String USER_ID = "local";

    private boolean enabled;

    private String ansi;

    private String telegramUserId;

    @NotBlank
    private String historyFile;

    @NotBlank
    private String outputDirectory;
}
