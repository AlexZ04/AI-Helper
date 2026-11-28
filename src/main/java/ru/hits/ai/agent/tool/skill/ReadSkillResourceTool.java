package ru.hits.ai.agent.tool.skill;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.skill.SkillManagerService;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class ReadSkillResourceTool implements Tool {

    private final SkillManagerService skillManagerService;

    @Override
    public String getName() {
        return "read_skill_resource";
    }

    @Override
    public String getDescription() {
        return "Read a UTF-8 text resource referenced by a registered skill. "
                + "Use this when the current task needs a reference or template from the skill.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object",
                "properties", Map.of(
                        "skill_name", Map.of("type", "string",
                                "description", "Exact skill name from the available skills catalog."),
                        "path", Map.of("type", "string",
                                "description", "Path relative to the skill directory, starting with references/ or assets/.")),
                "required", List.of("skill_name", "path"),
                "additionalProperties", false);
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        JsonNode name = arguments.path("skill_name");
        JsonNode path = arguments.path("path");
        if (!name.isString() || name.asString().isBlank() || !path.isString() || path.asString().isBlank()) {
            return "Provide a skill_name and a relative resource path.";
        }

        try {
            return skillManagerService.readResource(name.asString(), path.asString())
                    .orElse("Resource unavailable. Use a UTF-8 file up to 64 KiB under references/ or assets/.");
        } catch (CharacterCodingException failure) {
            return "The resource must be UTF-8 text.";
        } catch (IOException failure) {
            return "Could not read the skill resource.";
        }
    }
}
