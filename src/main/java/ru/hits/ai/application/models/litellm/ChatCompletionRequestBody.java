package ru.hits.ai.application.models.litellm;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatCompletionRequestBody {

    private String model;

    private List<ChatMessageRequest> messages;

    @JsonProperty("max_tokens")
    private int maxTokens;

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<ChatToolDefinition> tools;

    @JsonProperty("tool_choice")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String toolChoice;
}
