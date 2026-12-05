package ru.hits.ai.application.processor.help;

import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.processor.AgentCommandProcessor;
import ru.hits.ai.application.messages.AgentMessages;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Показывает пользователю доступные команды и их назначение.
 */
@Service
public class HelpCommandProcessor implements AgentCommandProcessor {

    @Override
    public AgentCommandResult process(SessionPlatform platform, String platformUserId, String arguments) {
        String text = Arrays.stream(AgentCommands.values())
                .map(command -> command.getValue() + " - " + command.getDescription())
                .collect(Collectors.joining("\n", AgentMessages.COMMANDS_HEADER, ""));
        return new AgentCommandResult(text);
    }

    @Override
    public AgentCommands command() {
        return AgentCommands.HELP;
    }
}
