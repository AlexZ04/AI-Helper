package ru.hits.ai.application.models.agent;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;
import java.util.Optional;

@Getter
@AllArgsConstructor
public class AgentResponse {

    private final Optional<String> text;
    private final List<String> notifications;
}
