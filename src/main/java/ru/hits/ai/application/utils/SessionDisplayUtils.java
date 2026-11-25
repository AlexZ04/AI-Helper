package ru.hits.ai.application.utils;

import lombok.experimental.UtilityClass;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.client.telegram.settings.TelegramMessages;
import ru.hits.ai.domain.entity.session.Session;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@UtilityClass
public class SessionDisplayUtils {

    private final DateTimeFormatter ACTIVITY_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")
            .withZone(ZoneId.systemDefault());

    public String formatSession(Session session) {
        return session.getTitle() + " · " + ACTIVITY_TIME.format(session.getUpdatedAt());
    }

    public AgentCommandResult prepareSessionSelection(String heading, List<Session> sessions, UUID activeSessionId, String nextPageCommand) {
        StringBuilder text = new StringBuilder(heading);
        List<String> selectionCommands = new ArrayList<>();

        for (Session session : sessions) {
            text.append('\n').append(selectionCommands.size() + 1).append(". ")
                    .append(formatSession(session));
            if (session.getId().equals(activeSessionId)) {
                text.append(TelegramMessages.CURRENT_SESSION_MARKER);
            }
            selectionCommands.add(AgentCommands.SWITCH_SESSION.getValue() + " " + session.getId());
        }
        return new AgentCommandResult(text.toString(), List.copyOf(selectionCommands), nextPageCommand);
    }
}
