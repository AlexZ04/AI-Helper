package ru.hits.ai.application.models.litellm;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ChatToolDefinition {

    private String type;

    private ChatToolFunctionDefinition function;
}
