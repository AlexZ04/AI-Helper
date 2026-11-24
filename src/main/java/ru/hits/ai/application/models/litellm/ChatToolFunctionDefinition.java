package ru.hits.ai.application.models.litellm;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;

@Data
@AllArgsConstructor
public class ChatToolFunctionDefinition {

    private String name;

    private String description;

    private Map<String, Object> parameters;
}
