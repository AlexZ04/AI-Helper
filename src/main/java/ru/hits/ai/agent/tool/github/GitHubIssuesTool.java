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
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Читает задачи репозитория GitHub и комментарии к ним.
 */
@Component
@RequiredArgsConstructor
public class GitHubIssuesTool implements Tool {

    private static final int DEFAULT_LIMIT = 10;
    private static final int MAX_LIMIT = 30;

    private final GitHubApiClient gitHubApiClient;
    private final GitHubSetupService gitHubSetupService;
    private final ObjectMapper objectMapper;

    @Override
    public String getName() {
        return "github_issues";
    }

    @Override
    public String getDescription() {
        return "Показывает issues репозитория GitHub. По умолчанию открытые, состояние меняется параметром state. "
                + "Pull request в список не входят. С параметром number возвращает одну issue с описанием и комментариями.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of(
                        "repo", Map.of("type", "string",
                                "description", "Репозиторий в формате owner/name. Владельца можно опустить — берётся владелец токена."),
                        "state", Map.of("type", "string", "enum", GitHubToolSupportUtility.STATES, "default", "open",
                                "description", "Какие issues показать: open, closed или all."),
                        "limit", Map.of("type", "integer", "minimum", 1, "maximum", MAX_LIMIT,
                                "default", DEFAULT_LIMIT, "description", "Максимальное количество issues в списке."),
                        "number", Map.of("type", "integer", "minimum", 1,
                                "description", "Номер конкретной issue для просмотра с комментариями.")),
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
            Integer number = GitHubToolSupportUtility.readIssueNumber(arguments);
            ObjectNode result;
            if (number == null) {
                String state = GitHubToolSupportUtility.readState(arguments);
                int limit = GitHubToolSupportUtility.readLimit(arguments, DEFAULT_LIMIT, MAX_LIMIT);
                result = gitHubApiClient.listIssues(repository, state, limit);
            } else {
                result = gitHubApiClient.getIssue(repository, number);
            }
            return objectMapper.writeValueAsString(result);
        } catch (IOException | IllegalArgumentException failure) {
            return failure.getMessage();
        }
    }
}
