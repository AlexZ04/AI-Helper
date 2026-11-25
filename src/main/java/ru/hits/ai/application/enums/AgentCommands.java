package ru.hits.ai.application.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum AgentCommands {

    START_NEW_SESSION("/new_session", "Начать новую сессию."),
    HELP("/help", "Показать список доступных команд.");

    private final String value;
    private final String description;
}
