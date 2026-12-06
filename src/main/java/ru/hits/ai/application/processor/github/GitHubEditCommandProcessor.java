package ru.hits.ai.application.processor.github;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.processor.AgentCommandProcessor;
import ru.hits.ai.application.service.github.GitHubFileEditService;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Обрабатывает явное подтверждение и отмену правки GitHub из интерфейса пользователя.
 */
@Service
@RequiredArgsConstructor
public class GitHubEditCommandProcessor implements AgentCommandProcessor {

    private static final String USAGE = "Используйте команду из предпросмотра GitHub, чтобы подтвердить или отменить правку.";
    private static final Pattern ACTION = Pattern.compile(
            "(confirm|cancel)\\s+([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})",
            Pattern.CASE_INSENSITIVE);

    private final GitHubFileEditService edits;

    @Override
    public AgentCommandResult process(SessionPlatform platform, String platformUserId, String arguments) {
        var match = ACTION.matcher(arguments.strip());
        if (!match.matches()) {
            return new AgentCommandResult(USAGE);
        }
        UUID id = UUID.fromString(match.group(2));
        String answer = "confirm".equalsIgnoreCase(match.group(1))
                ? edits.confirm(platform, platformUserId, id)
                : edits.cancel(platform, platformUserId, id);
        return new AgentCommandResult(answer);
    }

    @Override
    public AgentCommands command() {
        return AgentCommands.GITHUB_EDIT;
    }
}
