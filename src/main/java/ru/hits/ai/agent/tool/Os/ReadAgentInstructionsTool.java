package ru.hits.ai.agent.tool.os;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.tool.AgentInstructionsService;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/**
 * Даёт агенту правила проекта для указанного пути из применимых файлов {@code AGENTS.md}.
 */
@Component
@RequiredArgsConstructor
public class ReadAgentInstructionsTool implements Tool {

    private final AgentInstructionsService instructionsService;

    @Override
    public String getName() {
        return "read_agent_instructions";
    }

    @Override
    public String getDescription() {
        return "Читает применимые AGENTS.md от корня /workspace до каталога целевого файла или папки.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object",
                "properties", Map.of("path", Map.of("type", "string",
                        "description", "Путь к файлу или существующему каталогу относительно /workspace. Для корня укажи точку.")),
                "required", List.of("path"),
                "additionalProperties", false);
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        JsonNode path = arguments.path("path");
        if (!path.isString() || path.asString().isBlank()) {
            return "Укажи путь относительно /workspace.";
        }
        return instructionsService.readInstructions(path.asString(), context);
    }
}
