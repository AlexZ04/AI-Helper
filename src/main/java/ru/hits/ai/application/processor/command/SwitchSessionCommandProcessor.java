package ru.hits.ai.application.processor.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.service.session.SessionService;
import ru.hits.ai.client.telegram.settings.TelegramMessages;

import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class SwitchSessionCommandProcessor implements AgentCommandProcessor {

    private static final Pattern SESSION_ID = Pattern.compile("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}", Pattern.CASE_INSENSITIVE);

    private final SessionService sessionService;

    @Override
    public AgentCommandResult process(SessionPlatform platform, String platformUserId, String arguments) {
        if (!SESSION_ID.matcher(arguments).matches()) {
            return new AgentCommandResult(TelegramMessages.SWITCH_SESSION_USAGE);
        }

        String text = sessionService.activateSession(platform, platformUserId, UUID.fromString(arguments))
                .map(session -> TelegramMessages.SESSION_OPENED.formatted(session.getTitle()))
                .orElse(TelegramMessages.SESSION_NOT_FOUND);
        return new AgentCommandResult(text);
    }

    @Override
    public AgentCommands command() {
        return AgentCommands.SWITCH_SESSION;
    }
}
