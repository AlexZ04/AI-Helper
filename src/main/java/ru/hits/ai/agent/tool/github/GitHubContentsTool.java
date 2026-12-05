package ru.hits.ai.agent.tool.github;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.github.GitHubSetupService;
import ru.hits.ai.application.utils.GitHubToolSupportUtility;
import ru.hits.ai.client.github.GitHubApiClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Получает содержимое файлов и каталогов репозитория GitHub.
 */
@Component
@RequiredArgsConstructor
public class GitHubContentsTool implements Tool {

    private final GitHubApiClient gitHubApiClient;
    private final GitHubSetupService gitHubSetupService;
    private final ObjectMapper objectMapper;

    @Override
    public String getName() {
        return "github_contents";
    }

    @Override
    public String getDescription() {
        return "Читает файл или показывает содержимое каталога репозитория GitHub, включая приватные. "
                + "Файлы больше 32 КиБ возвращаются только ссылкой.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of(
                        "repo", Map.of("type", "string",
                                "description", "Репозиторий в формате owner/name. Владельца можно опустить — берётся владелец токена."),
                        "path", Map.of("type", "string", "default", "/",
                                "description", "Путь к файлу или каталогу внутри репозитория. По умолчанию — корень."),
                        "ref", Map.of("type", "string",
                                "description", "Ветка или тег. По умолчанию — ветка по умолчанию репозитория.")),
                "required", List.of("repo"), "additionalProperties", false);
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        String tokenPrompt = gitHubSetupService.tokenPrompt(context);
        if (tokenPrompt != null) {
            return tokenPrompt;
        }
        try {
            String repository = gitHubApiClient.resolveRepository(GitHubToolSupportUtility.readRepository(arguments));
            String path = arguments.path("path").asString("/");
            String ref = arguments.path("ref").asString("").strip();
            return objectMapper.writeValueAsString(
                    gitHubApiClient.readContents(repository, path, ref.isEmpty() ? null : ref));
        } catch (IOException | IllegalArgumentException failure) {
            return failure.getMessage();
        }
    }
}
