package ru.hits.ai.application.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Перечисляет команды агента и их описания для пользовательских интерфейсов.
 */
@Getter
@RequiredArgsConstructor
public enum AgentCommands {

    START_NEW_SESSION("/new_session", "Начать новую сессию."),
    LIST_SESSIONS("/sessions", "Показать список сессий по страницам и выбрать диалог."),
    CURRENT_SESSION("/current_session", "Показать текущую сессию."),
    SWITCH_SESSION("/switch_session", "Открыть сессию по названию: /switch_session <название>."),
    CHANGE_MODEL("/change_model", "Выбрать модель для текущей сессии."),
    CURRENT_MODEL("/current_model", "Показать текущую модель."),
    GITHUB_EDIT("/github_edit", "Подтвердить или отменить подготовленную правку GitHub."),
    CALENDAR_CONNECT("/calendar_connect", "Подключить свой Google Calendar."),
    CALENDAR_DISCONNECT("/calendar_disconnect", "Отключить свой Google Calendar."),
    HELP("/help", "Показать список доступных команд.");

    private final String value;
    private final String description;
}
