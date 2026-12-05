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
 * Читает сведения о пул-реквестах репозитория GitHub.
 */
@Component
@RequiredArgsConstructor
public class GitHubPullRequestsTool implements Tool {

    private static final int DEFAULT_LIMIT = 10;
    private static final int MAX_LIMIT = 30;

    private final GitHubApiClient gitHubApiClient;
    private final GitHubSetupService gitHubSetupService;
    private final ObjectMapper objectMapper;

    @Override
    public String getName() {
        return "github_pull_requests";
    }

    @Override
    public String getDescription() {
        return "Показывает pull request'ы репозитория GitHub: номер, заголовок, статус, ветки и автор. "
                + "По умолчанию открытые, состояние меняется параметром state.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of(
                        "repo", Map.of("type", "string",
                                "description", "Репозиторий в формате owner/name. Владельца можно опустить — берётся владелец токена."),
                        "state", Map.of("type", "string", "enum", GitHubToolSupportUtility.STATES, "default", "open",
                                "description", "Какие pull request'ы показать: open, closed или all."),
                        "limit", Map.of("type", "integer", "minimum", 1, "maximum", MAX_LIMIT,
                                "default", DEFAULT_LIMIT, "description", "Максимальное количество pull request'ов.")),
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
            String state = GitHubToolSupportUtility.readState(arguments);
            int limit = GitHubToolSupportUtility.readLimit(arguments, DEFAULT_LIMIT, MAX_LIMIT);
            return objectMapper.writeValueAsString(gitHubApiClient.listPullRequests(repository, state, limit));
        } catch (IOException | IllegalArgumentException failure) {
            return failure.getMessage();
        }
    }
}
