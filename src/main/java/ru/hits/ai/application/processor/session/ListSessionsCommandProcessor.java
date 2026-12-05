package ru.hits.ai.application.processor.session;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.processor.AgentCommandProcessor;
import ru.hits.ai.application.service.session.SessionService;
import ru.hits.ai.application.utils.SessionDisplayUtils;
import ru.hits.ai.domain.entity.session.Session;
import ru.hits.ai.application.messages.AgentMessages;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Показывает историю диалогов с возможностью открыть выбранную сессию.
 */
@Service
@RequiredArgsConstructor
public class ListSessionsCommandProcessor implements AgentCommandProcessor {

    private static final int PAGE_SIZE = 10;
    private static final Pattern PAGE_NUMBER = Pattern.compile("[1-9][0-9]{0,7}");

    private final SessionService sessionService;

    @Override
    public AgentCommandResult process(SessionPlatform platform, String platformUserId, String arguments) {
        String requestedPage = arguments.strip();
        if (!requestedPage.isEmpty() && !PAGE_NUMBER.matcher(requestedPage).matches()) {
            return new AgentCommandResult(AgentMessages.SESSIONS_PAGE_USAGE);
        }

        int pageNumber = requestedPage.isEmpty() ? 1 : Integer.parseInt(requestedPage);
        Slice<Session> sessions = sessionService.findSessionsByRecentActivity(pageNumber - 1, PAGE_SIZE);
        if (sessions.isEmpty()) {
            return new AgentCommandResult(pageNumber == 1
                    ? AgentMessages.NO_SESSIONS : AgentMessages.SESSIONS_PAGE_NOT_FOUND);
        }

        UUID activeSessionId = sessionService.findActiveSession(platform, platformUserId)
                .map(Session::getId)
                .orElse(null);

        String nextPageCommand = sessions.hasNext() ? command().getValue() + " " + (pageNumber + 1) : null;
        return SessionDisplayUtils.prepareSessionSelection(AgentMessages.SESSIONS_PAGE_HEADER.formatted(pageNumber),
                sessions.getContent(), activeSessionId, nextPageCommand);
    }

    @Override
    public AgentCommands command() {
        return AgentCommands.LIST_SESSIONS;
    }
}
