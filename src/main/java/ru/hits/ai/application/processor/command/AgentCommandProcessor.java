package ru.hits.ai.application.processor.command;

import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;

public interface AgentCommandProcessor {

    AgentCommandResult process(SessionPlatform platform, String platformUserId, String arguments);

    AgentCommands command();
}
