package ru.hits.ai.application.processor.session;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.processor.AgentCommandProcessor;
import ru.hits.ai.application.service.session.SessionService;
import ru.hits.ai.application.utils.SessionDisplayUtils;
import ru.hits.ai.application.messages.AgentMessages;

/**
 * Показывает сведения о текущем диалоге.
 */
@Service
@RequiredArgsConstructor
public class CurrentSessionCommandProcessor implements AgentCommandProcessor {

    private final SessionService sessionService;

    @Override
    public AgentCommandResult process(SessionPlatform platform, String platformUserId, String arguments) {
        String text = sessionService.findActiveSession(platform, platformUserId)
                .map(session -> AgentMessages.CURRENT_SESSION_DETAILS.formatted(SessionDisplayUtils.formatSession(session)))
                .orElse(AgentMessages.NO_ACTIVE_SESSION);
        return new AgentCommandResult(text);
    }

    @Override
    public AgentCommands command() {
        return AgentCommands.CURRENT_SESSION;
    }
}
