package ru.hits.ai.application.utils;

import lombok.experimental.UtilityClass;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.models.command.AgentCommandSelection;
import ru.hits.ai.client.telegram.settings.TelegramMessages;
import ru.hits.ai.domain.entity.session.Session;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@UtilityClass
public class SessionDisplayUtils {

    private final DateTimeFormatter ACTIVITY_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")
            .withZone(ZoneId.systemDefault());

    public String formatSession(Session session) {
        return session.getTitle() + " · " + ACTIVITY_TIME.format(session.getUpdatedAt());
    }

    public AgentCommandResult prepareSessionSelection(String heading, List<Session> sessions, UUID activeSessionId, String nextPageCommand) {
        StringBuilder text = new StringBuilder(heading);
        List<AgentCommandSelection> selections = new ArrayList<>();
        Map<String, Long> titleCounts = sessions.stream()
                .collect(Collectors.groupingBy(session -> session.getTitle().toLowerCase(Locale.ROOT), Collectors.counting()));

        for (Session session : sessions) {
            String display = formatSession(session);
            text.append('\n').append(selections.size() + 1).append(". ")
                    .append(display);
            if (session.getId().equals(activeSessionId)) {
                text.append(TelegramMessages.CURRENT_SESSION_MARKER);
            }
            String title = session.getTitle();
            String label = titleCounts.get(title.toLowerCase(Locale.ROOT)) > 1 ? display : title;
            String command = AgentCommands.SWITCH_SESSION.getValue() + " " + session.getId();
            selections.add(new AgentCommandSelection(label, command));
        }
        return new AgentCommandResult(text.toString(), List.copyOf(selections), nextPageCommand);
    }
}
