package ru.hits.ai.application.processor.command;

import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;

public interface AgentCommandProcessor {

    String process(SessionPlatform platform, String platformUserId);

    AgentCommands command();
}
