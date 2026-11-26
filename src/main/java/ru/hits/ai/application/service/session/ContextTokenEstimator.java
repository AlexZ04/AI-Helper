package ru.hits.ai.application.service.session;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.litellm.ChatToolDefinition;
import ru.hits.ai.infrastructure.litellm.LiteLlmClient;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class ContextTokenEstimator {

    private final ObjectMapper objectMapper;
    private final LiteLlmClient liteLlmClient;

    public int estimateContextTokens(String modelAlias, List<ChatMessageRequest> messages, List<ChatToolDefinition> tools) {
        return liteLlmClient.countInputTokens(modelAlias, messages, tools)
                .orElseGet(() -> {
                    log.debug("Подсчёт для модели {} по размеру JSON", modelAlias);
                    return reserveEstimateBySize(messages, tools);
                });
    }

    public int reserveEstimateBySize(List<ChatMessageRequest> messages, List<ChatToolDefinition> tools) {
        int utf8Bytes = objectMapper.writeValueAsBytes(Map.of("messages", messages, "tools", tools)).length;
        return 16 + Math.ceilDiv(utf8Bytes, 3); // примерная формула для быстрой оценки (3 байта UTF‑8 на токен + 16 на запрос)
    }
}
