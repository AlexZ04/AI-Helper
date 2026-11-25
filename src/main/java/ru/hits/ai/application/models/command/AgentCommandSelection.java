package ru.hits.ai.application.models.command;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class AgentCommandSelection {

    private final String label;
    private final String command;
}
