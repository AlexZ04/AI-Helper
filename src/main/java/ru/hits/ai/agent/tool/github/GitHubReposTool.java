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
import java.util.Map;

/**
 * Показывает агенту доступные репозитории GitHub.
 */
@Component
@RequiredArgsConstructor
public class GitHubReposTool implements Tool {

    private static final int DEFAULT_LIMIT = 10;
    private static final int MAX_LIMIT = 30;

    private final GitHubApiClient gitHubApiClient;
    private final GitHubSetupService gitHubSetupService;
    private final ObjectMapper objectMapper;

    @Override
    public String getName() {
        return "github_repos";
    }

    @Override
    public String getDescription() {
        return "Показывает репозитории пользователя GitHub, свежие изменения первыми. "
                + "По умолчанию — репозитории владельца токена, включая приватные. "
                + "Для чужого аккаунта укажите owner. Отмечай язык, число открытых issues и дату последнего изменения.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of(
                        "owner", Map.of("type", "string",
                                "description", "Владелец репозиториев. По умолчанию — владелец токена."),
                        "limit", Map.of("type", "integer", "minimum", 1, "maximum", MAX_LIMIT,
                                "default", DEFAULT_LIMIT, "description", "Максимальное количество репозиториев.")),
                "additionalProperties", false);
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        String tokenPrompt = gitHubSetupService.tokenPrompt(context);
        if (tokenPrompt != null) {
            return tokenPrompt;
        }
        try {
            String owner = GitHubToolSupportUtility.readOwner(arguments);
            int limit = GitHubToolSupportUtility.readLimit(arguments, DEFAULT_LIMIT, MAX_LIMIT);
            return objectMapper.writeValueAsString(gitHubApiClient.listRepositories(owner, limit));
        } catch (IOException | IllegalArgumentException failure) {
            return failure.getMessage();
        }
    }
}
