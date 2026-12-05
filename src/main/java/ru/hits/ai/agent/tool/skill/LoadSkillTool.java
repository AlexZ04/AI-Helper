package ru.hits.ai.agent.tool.skill;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.skill.SkillManagerService;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Загружает инструкции выбранного навыка в контекст текущего запроса.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoadSkillTool implements Tool {

    private final SkillManagerService skillManagerService;

    @Override
    public String getName() {
        return "load_skill";
    }

    @Override
    public String getDescription() {
        return "Загружает навык из каталога в контекст текущей задачи. "
                + "Вызови этот инструмент перед применением навыка.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object",
                "properties", Map.of("name", Map.of("type", "string",
                        "description", "Точное имя навыка из каталога.")),
                "required", List.of("name"),
                "additionalProperties", false);
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        JsonNode nameArgument = arguments.path("name");
        if (!nameArgument.isString() || nameArgument.asString().isBlank()) {
            return "Укажи имя навыка из каталога.";
        }

        String name = nameArgument.asString();
        if (context.getActiveSkills().containsKey(name)) {
            return "Навык уже загружен для текущей задачи: " + name;
        }

        try {
            var content = skillManagerService.loadSkill(name);
            if (content.isEmpty()) {
                return "Навык недоступен. Укажи точное имя из каталога.";
            }
            context.activateSkill(name, content.get());
            return "Навык загружен для текущей задачи: " + name;
        } catch (IOException failure) {
            log.warn("Не удалось прочитать навык {}: {}", name, failure.getClass().getSimpleName());
            return "Не удалось прочитать навык.";
        }
    }
}
