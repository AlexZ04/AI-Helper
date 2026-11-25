package ru.hits.ai.application.processor.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.service.session.SessionService;

@Service
@RequiredArgsConstructor
public class StartNewSessionCommandProcessor implements AgentCommandProcessor {

    private final SessionService sessionService;

    @Override
    public String process(SessionPlatform platform, String platformUserId) {
        sessionService.startNewSession(platform, platformUserId);
        return "Новая сессия создана";
    }

    @Override
    public AgentCommands command() {
        return AgentCommands.START_NEW_SESSION;
    }
}
