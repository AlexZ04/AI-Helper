package ru.hits.ai.application.models.litellm;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

@Getter
@AllArgsConstructor
public class TokenCountRequest {

    private final String model;
    private final List<ChatMessageRequest> messages;
    private final List<ChatToolDefinition> tools;
}
