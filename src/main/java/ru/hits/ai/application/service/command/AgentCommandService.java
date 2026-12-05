package ru.hits.ai.application.service.command;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.processor.AgentCommandProcessor;
import ru.hits.ai.application.messages.AgentMessages;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Распознаёт команды пользователя и передаёт их подходящим обработчикам.
 */
@Service
@RequiredArgsConstructor
public class AgentCommandService {

    private final List<AgentCommandProcessor> processors;
    private Map<String, AgentCommandProcessor> processorsMap;

    @PostConstruct
    private void init() {
        processorsMap = processors.stream()
                .collect(Collectors.toUnmodifiableMap(processor -> processor.command().getValue(), Function.identity()));
    }

    public AgentCommandResult processCommand(String input, SessionPlatform platform, String platformUserId) {
        String[] parts = input.strip().split("\\s+", 2);
        String command = parts[0];
        String arguments = parts.length == 2 ? parts[1] : "";

        AgentCommandProcessor processor = processorsMap.get(command);
        if (processor == null) {
            processor = processorsMap.get(command.replace('_', '-'));
        }
        if (processor == null) {
            return new AgentCommandResult(AgentMessages.UNKNOWN_COMMAND);
        }

        return processor.process(platform, platformUserId, arguments);
    }
}
