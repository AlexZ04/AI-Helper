package ru.hits.ai.application.processor.command;

import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;

@Service
public class StartNewSessionCommandProcessor implements AgentCommandProcessor {

    @Override
    public String process() {
        return "Заглушка";
    }

    @Override
    public AgentCommands command() {
        return AgentCommands.START_NEW_SESSION;
    }
}
