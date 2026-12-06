package ru.hits.ai.client.cli.protocol;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Сообщение протокола с типом события и текстом для терминала или приложения.
 */
@Getter
@RequiredArgsConstructor
public class CliMessage {

    private final CliEventType eventType;
    private final String text;
}
