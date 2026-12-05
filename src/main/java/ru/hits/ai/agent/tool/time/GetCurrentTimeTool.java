package ru.hits.ai.agent.tool.time;

import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import tools.jackson.databind.JsonNode;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Map;

/**
 * Возвращает текущее локальное время приложения.
 */
@Component
public class GetCurrentTimeTool implements Tool {

    @Override
    public String getName() {
        return "get_current_time";
    }

    @Override
    public String getDescription() {
        return "Возвращает текущую местную дату и время, смещение относительно UTC и часовой пояс. Используй для вопросов о текущем времени.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of(), "additionalProperties", false);
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        if (!arguments.isEmpty()) {
            return "Инструмент не принимает аргументы.";
        }

        ZonedDateTime currentTime = ZonedDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        return currentTime.format(DateTimeFormatter.ISO_ZONED_DATE_TIME);
    }
}
