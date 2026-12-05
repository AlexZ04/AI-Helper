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

/**
 * Читает выбранный текстовый ресурс зарегистрированного навыка.
 */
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
        return "Читает текстовый ресурс в кодировке UTF-8, на который ссылается зарегистрированный навык. "
                + "Вызывай, когда для текущей задачи нужна справка или шаблон из навыка.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object",
                "properties", Map.of(
                        "skill_name", Map.of("type", "string",
                                "description", "Точное имя навыка из каталога."),
                        "path", Map.of("type", "string",
                                "description", "Путь относительно каталога навыка, начиная с references/ или assets/.")),
                "required", List.of("skill_name", "path"),
                "additionalProperties", false);
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        JsonNode name = arguments.path("skill_name");
        JsonNode path = arguments.path("path");
        if (!name.isString() || name.asString().isBlank() || !path.isString() || path.asString().isBlank()) {
            return "Укажи skill_name и относительный путь к ресурсу.";
        }

        try {
            return skillManagerService.readResource(name.asString(), path.asString())
                    .orElse("Ресурс недоступен. Укажи текстовый файл UTF-8 размером до 64 КиБ из references/ или assets/.");
        } catch (CharacterCodingException failure) {
            return "Ресурс должен содержать текст в кодировке UTF-8.";
        } catch (IOException failure) {
            return "Не удалось прочитать ресурс навыка.";
        }
    }
}
