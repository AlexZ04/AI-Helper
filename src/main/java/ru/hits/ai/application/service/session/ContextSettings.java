package ru.hits.ai.application.service.session;

import jakarta.validation.constraints.*;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.util.Map;

/**
 * Задаёт бюджеты моделей и параметры сжатия истории диалога.
 */
@Data
@Validated
@Component
@ConfigurationProperties(prefix = "ai-helper.agent.context")
public class ContextSettings {

    @Min(1)
    private int windowTokens;

    private Map<String, @Min(1) Integer> modelWindowTokens = Map.of();

    @DecimalMin(value = "0", inclusive = false)
    @DecimalMax(value = "1", inclusive = false)
    private double compactionThreshold;

    @Min(1)
    private int reservedOutputTokens;

    @Min(1)
    private int recentMessagesCount;

    @Min(1)
    private int maxCompactionsPerRequest;

    @NotBlank
    private String summaryModel;

    @Min(1)
    private int summaryOutputTokens;

    @NotBlank
    private String summaryPrompt;

    public int inputBudget(String modelAlias, int outputTokens) {
        return Math.max(0, modelWindowTokens.getOrDefault(modelAlias, windowTokens) - outputTokens);
    }
}
