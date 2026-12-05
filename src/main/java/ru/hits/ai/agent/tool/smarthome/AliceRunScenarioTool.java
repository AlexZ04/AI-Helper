package ru.hits.ai.agent.tool.smarthome;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.infrastructure.smarthome.YandexSmartHomeService;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Запускает заранее созданный сценарий умного дома Яндекса по названию.
 */
@Component
@RequiredArgsConstructor
public class AliceRunScenarioTool implements Tool {

    private final YandexSmartHomeService smartHomeService;

    @Override
    public String getName() {
        return "alice_run_scenario";
    }

    @Override
    public String getDescription() {
        return "Запускает заранее созданный сценарий умного дома Яндекса по точному названию. "
                + "Вызывай только по явной просьбе пользователя выполнить действие. Если точное название неизвестно, сначала вызови alice_list_scenarios.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object",
                "properties", Map.of("scenario_name", Map.of("type", "string",
                        "description", "Название сценария в приложении умного дома Яндекса.")),
                "required", List.of("scenario_name"),
                "additionalProperties", false);
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        JsonNode scenarioName = arguments.path("scenario_name");
        if (!scenarioName.isString() || scenarioName.asString().isBlank()) {
            return "Укажите название сценария.";
        }

        try {
            return smartHomeService.runScenario(scenarioName.asString());
        } catch (IOException failure) {
            return failure.getMessage();
        }
    }
}
