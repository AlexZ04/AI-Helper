package ru.hits.ai.application.processor.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.service.session.SessionService;
import ru.hits.ai.application.utils.SessionDisplayUtils;
import ru.hits.ai.domain.entity.session.Session;
import ru.hits.ai.client.telegram.settings.TelegramMessages;

import java.util.ArrayList;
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

        StringBuilder text = new StringBuilder(TelegramMessages.RECENT_SESSIONS_HEADER);
        List<String> selectionCommands = new ArrayList<>();
        for (Session session : sessions) {
            text.append('\n').append(selectionCommands.size() + 1).append(". ")
                    .append(SessionDisplayUtils.format(session));

            if (session.getId().equals(activeSessionId)) {
                text.append(TelegramMessages.CURRENT_SESSION_MARKER);
            }
            selectionCommands.add(AgentCommands.SWITCH_SESSION.getValue() + " " + session.getId());
        }
        return new AgentCommandResult(text.toString(), List.copyOf(selectionCommands));
    }

    @Override
    public AgentCommands command() {
        return AgentCommands.LIST_SESSIONS;
    }
}
