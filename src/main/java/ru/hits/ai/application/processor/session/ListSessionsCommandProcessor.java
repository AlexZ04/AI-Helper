package ru.hits.ai.application.processor.session;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.processor.AgentCommandProcessor;
import ru.hits.ai.application.service.session.SessionService;
import ru.hits.ai.application.utils.SessionDisplayUtils;
import ru.hits.ai.domain.entity.session.Session;
import ru.hits.ai.client.telegram.settings.TelegramMessages;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ListSessionsCommandProcessor implements AgentCommandProcessor {

    private static final int SESSION_LIMIT = 5;

    private final SessionService sessionService;

    @Override
    public AgentCommandResult process(SessionPlatform platform, String platformUserId, String arguments) {
        List<Session> sessions = sessionService.findRecentSessions(SESSION_LIMIT);
        if (sessions.isEmpty()) {
            return new AgentCommandResult(TelegramMessages.NO_SESSIONS);
        }

        UUID activeSessionId = sessionService.findActiveSession(platform, platformUserId)
                .map(Session::getId)
                .orElse(null);

        return SessionDisplayUtils.prepareSessionSelection(TelegramMessages.RECENT_SESSIONS_HEADER, sessions, activeSessionId, null);
    }

    @Override
    public AgentCommands command() {
        return AgentCommands.LIST_SESSIONS;
    }
}
