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
        return "Load a skill from the available skills catalog into the current task context. "
                + "Call this before applying the skill.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object",
                "properties", Map.of("name", Map.of("type", "string",
                        "description", "Exact skill name from the available skills catalog.")),
                "required", List.of("name"),
                "additionalProperties", false);
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        JsonNode nameArgument = arguments.path("name");
        if (!nameArgument.isString() || nameArgument.asString().isBlank()) {
            return "Provide the name of a skill from the catalog.";
        }

        String name = nameArgument.asString();
        if (context.getActiveSkills().containsKey(name)) {
            return "Skill is already active for this task: " + name;
        }

        try {
            var content = skillManagerService.loadSkill(name);
            if (content.isEmpty()) {
                return "Skill is unavailable. Use the exact name from the catalog.";
            }
            context.activateSkill(name, content.get());
            return "Skill loaded for this task: " + name;
        } catch (IOException failure) {
            log.warn("Не удалось прочитать навык {}: {}", name, failure.getClass().getSimpleName());
            return "Could not read the skill.";
        }
    }
}
