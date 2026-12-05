package ru.hits.ai.application.service.session;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.litellm.ChatToolDefinition;
import ru.hits.ai.client.litellm.LiteLlmClient;
import ru.hits.ai.application.service.image.ImageContextService;

import java.util.List;

/**
 * Оценивает число входных токенов, чтобы запрос к модели уложился в её окно контекста.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ContextTokenEstimator {

    private final LiteLlmClient liteLlmClient;
    private final ImageContextService imageContextService;

    public int estimateContextTokens(String modelAlias, List<ChatMessageRequest> messages, List<ChatToolDefinition> tools) {
        return liteLlmClient.countInputTokens(modelAlias, messages, tools)
                .orElseGet(() -> {
                    log.debug("Подсчёт для модели {} по размеру JSON", modelAlias);
                    return reserveEstimateBySize(messages, tools);
                });
    }

    public int reserveEstimateBySize(List<ChatMessageRequest> messages, List<ChatToolDefinition> tools) {
        return imageContextService.estimateRequestTokens(messages, tools);
    }
}
