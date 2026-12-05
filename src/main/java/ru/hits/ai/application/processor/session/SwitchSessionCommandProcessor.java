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
import ru.hits.ai.application.messages.AgentMessages;
import ru.hits.ai.domain.entity.session.Session;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Находит подходящие диалоги и переключает интерфейс на выбранную сессию.
 */
@Service
@RequiredArgsConstructor
public class SwitchSessionCommandProcessor implements AgentCommandProcessor {

    private static final int PAGE_SIZE = 5;
    private static final String UUID_PATTERN = "[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}";
    private static final Pattern SESSION_ID = Pattern.compile(UUID_PATTERN, Pattern.CASE_INSENSITIVE);
    private static final Pattern NEXT_PAGE = Pattern.compile("#([1-9][0-9]{0,7}):(" + UUID_PATTERN + ")", Pattern.CASE_INSENSITIVE);

    private final SessionService sessionService;

    @Override
    public AgentCommandResult process(SessionPlatform platform, String platformUserId, String arguments) {
        if (arguments.isBlank()) {
            return new AgentCommandResult(AgentMessages.SWITCH_SESSION_USAGE);
        }
        if (SESSION_ID.matcher(arguments).matches()) {
            return openSession(platform, platformUserId, UUID.fromString(arguments));
        }

        Matcher page = NEXT_PAGE.matcher(arguments);
        if (page.matches()) {
            int pageNumber = Integer.parseInt(page.group(1));
            UUID anchorId = UUID.fromString(page.group(2));
            return sessionService.findSessionTitle(anchorId)
                    .map(title -> switchByTitle(platform, platformUserId, title, pageNumber))
                    .orElseGet(() -> new AgentCommandResult(AgentMessages.SESSION_NOT_FOUND));
        }

        return switchByTitle(platform, platformUserId, arguments, 0);
    }

    private AgentCommandResult switchByTitle(SessionPlatform platform, String platformUserId, String title, int pageNumber) {
        Slice<Session> matches = sessionService.findSessionsByTitle(title, pageNumber, PAGE_SIZE);
        if (matches.isEmpty()) {
            return new AgentCommandResult(AgentMessages.SESSION_NOT_FOUND);
        }
        if (pageNumber == 0 && matches.getNumberOfElements() == 1 && !matches.hasNext()) {
            return openSession(platform, platformUserId, matches.getContent().getFirst().getId());
        }

        UUID activeSessionId = sessionService.findActiveSession(platform, platformUserId)
                .map(Session::getId)
                .orElse(null);

        String nextPageCommand = matches.hasNext()
                ? command().getValue() + " #" + (pageNumber + 1) + ":" + matches.getContent().getFirst().getId()
                : null;
        return SessionDisplayUtils.prepareSessionSelection(
                AgentMessages.DUPLICATE_SESSION_TITLES, matches.getContent(), activeSessionId, nextPageCommand
        );
    }

    private AgentCommandResult openSession(SessionPlatform platform, String platformUserId, UUID sessionId) {
        String text = sessionService.activateSession(platform, platformUserId, sessionId)
                .map(session -> AgentMessages.SESSION_OPENED.formatted(session.getTitle()))
                .orElse(AgentMessages.SESSION_NOT_FOUND);
        return new AgentCommandResult(text);
    }

    @Override
    public AgentCommands command() {
        return AgentCommands.SWITCH_SESSION;
    }
}
