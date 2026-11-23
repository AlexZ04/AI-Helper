package ru.hits.ai.client.telegram.settings;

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
@ConfigurationProperties(prefix = "ai-helper.telegram")
public class TelegramBaseSettings {

    @NotBlank
    private String apiBaseUrl;

    @NotBlank
    private String startMessage;

    @Min(1)
    @Max(50)
    private int pollTimeoutSeconds;

    @Min(1)
    private int retryDelaySeconds;

    @Min(1)
    private int maxLoginAttempts;

    @Min(1)
    private int loginWindowSeconds;

}
