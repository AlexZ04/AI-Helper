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
 * Читает историю коммитов репозитория GitHub.
 */
@Component
@RequiredArgsConstructor
public class GitHubCommitsTool implements Tool {

    private static final int DEFAULT_LIMIT = 10;
    private static final int MAX_LIMIT = 30;

    private final GitHubApiClient gitHubApiClient;
    private final GitHubSetupService gitHubSetupService;
    private final ObjectMapper objectMapper;

    @Override
    public String getName() {
        return "github_commits";
    }

    @Override
    public String getDescription() {
        return "Показывает последние коммиты репозитория GitHub: короткий хеш, автор, дата и первая строка сообщения. "
                + "Ветку или тег задаёт параметр branch, по умолчанию — ветка по умолчанию репозитория.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of(
                        "repo", Map.of("type", "string",
                                "description", "Репозиторий в формате owner/name. Владельца можно опустить — берётся владелец токена."),
                        "branch", Map.of("type", "string",
                                "description", "Ветка, тег или SHA для просмотра истории."),
                        "limit", Map.of("type", "integer", "minimum", 1, "maximum", MAX_LIMIT,
                                "default", DEFAULT_LIMIT, "description", "Максимальное количество коммитов.")),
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
            String branch = arguments.path("branch").asString("").strip();
            int limit = GitHubToolSupportUtility.readLimit(arguments, DEFAULT_LIMIT, MAX_LIMIT);
            return objectMapper.writeValueAsString(
                    gitHubApiClient.listCommits(repository, branch.isEmpty() ? null : branch, limit));
        } catch (IOException | IllegalArgumentException failure) {
            return failure.getMessage();
        }
    }
}
