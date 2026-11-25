package ru.hits.ai.application.processor.command;

import ru.hits.ai.application.enums.AgentCommands;

public interface AgentCommandProcessor {

    String process();

    AgentCommands command();
}
