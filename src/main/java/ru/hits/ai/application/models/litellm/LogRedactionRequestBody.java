package ru.hits.ai.application.models.litellm;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;
import java.util.Map;

@Getter
@AllArgsConstructor
public class LogRedactionRequestBody {

    private final String model;
    private final List<ChatMessageRequest> messages;

    @JsonProperty("max_tokens")
    private final int maxTokens;

    @JsonProperty("response_format")
    private final Map<String, Object> responseFormat;

    @JsonProperty("reasoning_effort")
    private final String reasoningEffort = "minimal";

    @JsonProperty("tool_choice")
    private final String toolChoice = "none";
}
