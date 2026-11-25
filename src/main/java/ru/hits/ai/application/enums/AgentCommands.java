package ru.hits.ai.application.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum AgentCommands {

    START_NEW_SESSION("/new_session");

    private final String value;
}
