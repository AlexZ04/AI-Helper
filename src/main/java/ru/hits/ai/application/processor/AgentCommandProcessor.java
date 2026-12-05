package ru.hits.ai.application.processor;

import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;

/**
 * Задаёт общий контракт для обработчиков команд агента.
 */
public interface AgentCommandProcessor {

    AgentCommandResult process(SessionPlatform platform, String platformUserId, String arguments);

    AgentCommands command();
}
