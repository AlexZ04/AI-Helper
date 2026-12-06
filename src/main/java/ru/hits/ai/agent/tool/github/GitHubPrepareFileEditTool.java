package ru.hits.ai.agent.tool.github;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.github.GitHubFileEditRequest;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.github.GitHubFileEditService;
import ru.hits.ai.application.service.github.GitHubSetupService;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Показывает предпросмотр создания или правки текстового файла на GitHub.
 */
@Component
@RequiredArgsConstructor
public class GitHubPrepareFileEditTool implements Tool {

    private final GitHubFileEditService editService;
    private final GitHubSetupService gitHubSetupService;

    @Override
    public String getName() {
        return "github_prepare_file_edit";
    }

    @Override
    public String getDescription() {
        return "Готовит diff создания нового текстового файла GitHub или замены точного уникального фрагмента. "
                + "Для создания передай create=true. Для правки сначала прочитай файл. Публикацию подтверждает пользователь отдельной командой.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of(
                        "repo", textField("Репозиторий owner/name."),
                        "path", textField("Путь к текстовому файлу."),
                        "create", Map.of("type", "boolean", "default", false,
                                "description", "true для создания нового файла. По умолчанию редактируется существующий файл."),
                        "base", textField("Целевая ветка. По умолчанию — основная ветка репозитория."),
                        "old_text", textField("Для редактирования обязателен точный уникальный исходный фрагмент. Пустая строка только для пустого файла. Для создания пропусти поле."),
                        "new_text", textField("При создании — полное содержимое нового файла. При редактировании — текст на замену."),
                        "title", textField("Заголовок коммита и черновика PR до 120 символов.")),
                "required", List.of("repo", "path", "new_text", "title"), "additionalProperties", false);
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        if (context.getFinalAnswer() != null) {
            return "В этом запросе итоговый ответ уже подготовлен.";
        }
        String tokenPrompt = gitHubSetupService.tokenPrompt(context);
        if (tokenPrompt != null) {
            return tokenPrompt;
        }
        try {
            String branch = arguments.path("base").isMissingNode() ? "" : readText(arguments, "base").strip();
            String oldText = readOriginalFragment(arguments);
            var request = new GitHubFileEditRequest(readText(arguments, "repo").strip(), readText(arguments, "path").strip(),
                    branch, oldText, readText(arguments, "new_text"), readText(arguments, "title").strip());
            String preview = editService.prepare(context.getPlatform(), context.getPlatformUserId(), request);
            context.addNotification(preview);
            context.completeRequest("Подготовил diff. Для публикации используй команду подтверждения из предпросмотра.");
            return "Предпросмотр отправлен пользователю. Ожидается подтверждение.";
        } catch (IOException | IllegalArgumentException failure) {
            return failure.getMessage();
        }
    }

    private String readOriginalFragment(JsonNode arguments) {
        JsonNode create = arguments.path("create");
        if (!create.isMissingNode() && !create.isBoolean()) {
            throw new IllegalArgumentException("Поле create должно быть логическим значением.");
        }
        if (!create.asBoolean(false)) {
            return readText(arguments, "old_text");
        }
        if (!arguments.path("old_text").isMissingNode()) {
            throw new IllegalArgumentException("При создании файла пропустите old_text.");
        }
        return null;
    }

    private Map<String, String> textField(String description) {
        return Map.of("type", "string", "description", description);
    }

    private String readText(JsonNode arguments, String name) {
        JsonNode value = arguments.path(name);
        if (!value.isString()) {
            throw new IllegalArgumentException("Поле " + name + " должно быть строкой.");
        }
        return value.asString();
    }
}
