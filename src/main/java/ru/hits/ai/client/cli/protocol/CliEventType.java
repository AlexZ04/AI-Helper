package ru.hits.ai.client.cli.protocol;

/**
 * Тип сообщения между терминалом и приложением. Порядок значений определяет их коды в протоколе.
 */
public enum CliEventType {
    AUTH,
    READY,
    ERROR,
    HISTORY,
    INPUT,
    READ_LINE,
    READ_SECRET,
    TEXT,
    NOTICE,
    MARKDOWN,
    PROGRESS,
    STOP_PROGRESS
}
