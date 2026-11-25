package ru.hits.ai.application.processor.command;

import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;

import java.util.Arrays;
import java.util.stream.Collectors;

@Service
public class HelpCommandProcessor implements AgentCommandProcessor {

    @Override
    public String process() {
        return Arrays.stream(AgentCommands.values())
                .map(command -> command.getValue() + " — " + command.getDescription())
                .collect(Collectors.joining("\n", "Доступные команды:\n", ""));
    }

    @Override
    public AgentCommands command() {
        return AgentCommands.HELP;
    }
}
