package ru.hits.ai.application.service;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.processor.command.AgentCommandProcessor;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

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

    public String processCommand(String command) {
        AgentCommandProcessor processor = processorsMap.get(command);
        if (processor == null) {
            return "Неизвестная команда.";
        }

        return processor.process();
    }
}
