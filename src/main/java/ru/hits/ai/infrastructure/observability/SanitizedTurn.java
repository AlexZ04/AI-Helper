package ru.hits.ai.infrastructure.observability;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class SanitizedTurn {

    private final String input;
    private final String output;
    private final String status;
    private final int redactionCount;
}
