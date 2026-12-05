package ru.hits.ai.application.processor.session;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.processor.AgentCommandProcessor;
import ru.hits.ai.application.service.session.SessionService;
import ru.hits.ai.application.messages.AgentMessages;

/**
 * Создаёт новый диалог и делает его активным в текущем интерфейсе.
 */
@Service
@RequiredArgsConstructor
public class StartNewSessionCommandProcessor implements AgentCommandProcessor {

    private final SessionService sessionService;

    @Override
    public AgentCommandResult process(SessionPlatform platform, String platformUserId, String arguments) {
        sessionService.startNewSession(platform, platformUserId);
        return new AgentCommandResult(AgentMessages.NEW_SESSION_CREATED);
    }

    @Override
    public AgentCommands command() {
        return AgentCommands.START_NEW_SESSION;
    }
}
