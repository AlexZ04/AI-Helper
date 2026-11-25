package ru.hits.ai.application.enums;

import java.util.Locale;

public enum MessageRole {
    SYSTEM,
    USER,
    ASSISTANT,
    TOOL;

    public String toApiValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static MessageRole fromApiValue(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
