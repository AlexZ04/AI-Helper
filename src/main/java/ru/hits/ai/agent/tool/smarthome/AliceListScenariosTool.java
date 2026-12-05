package ru.hits.ai.agent.tool.smarthome;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.smarthome.YandexScenario;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.infrastructure.smarthome.YandexSmartHomeService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Показывает агенту доступные сценарии умного дома Яндекса.
 */
@Component
@RequiredArgsConstructor
public class AliceListScenariosTool implements Tool {

    private final YandexSmartHomeService smartHomeService;
    private final ObjectMapper objectMapper;

    @Override
    public String getName() {
        return "alice_list_scenarios";
    }

    @Override
    public String getDescription() {
        return "Возвращает названия, идентификаторы и статус доступных сценариев умного дома Яндекса. "
                + "Используй для просмотра сценариев и подбора активного сценария по просьбе пользователя.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of(), "additionalProperties", false);
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        try {
            List<YandexScenario> scenarios = smartHomeService.listScenarios();
            return objectMapper.writeValueAsString(scenarios);
        } catch (IOException failure) {
            return failure.getMessage();
        }
    }
}
