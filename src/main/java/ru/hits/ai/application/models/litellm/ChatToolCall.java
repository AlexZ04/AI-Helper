package ru.hits.ai.application.models.litellm;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ChatToolCall {

    private String id;

    private String type;

    private ChatToolFunctionCall function;
}
