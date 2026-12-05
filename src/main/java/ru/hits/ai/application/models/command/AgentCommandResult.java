package ru.hits.ai.application.models.command;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

/**
 * Передаёт интерфейсу текст результата команды и доступные варианты выбора.
 */
@Getter
@AllArgsConstructor
public class AgentCommandResult {

    private final String text;
    private final List<AgentCommandSelection> selections;
    private final String nextPageCommand;

    public AgentCommandResult(String text) {
        this(text, List.of(), null);
    }
}
