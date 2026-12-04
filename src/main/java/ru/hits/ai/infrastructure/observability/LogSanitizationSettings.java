package ru.hits.ai.infrastructure.observability;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Data
@Component
@Validated
@ConfigurationProperties(prefix = "ai-helper.observability.text-logging")
public class LogSanitizationSettings {

    private boolean enabled;

    @NotBlank
    private String model;

    @NotBlank
    private String systemPrompt;

    @Min(100)
    @Max(10000)
    private int maxCharactersPerField;

    @Min(256)
    @Max(8192)
    private int maxOutputTokens;

    @Min(1)
    @Max(256)
    private int maxRedactions;
}
