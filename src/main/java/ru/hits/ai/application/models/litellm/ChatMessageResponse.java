package ru.hits.ai.application.models.litellm;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import tools.jackson.databind.JsonNode;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ChatMessageResponse {

    private String content;

    @JsonIgnore
    private String finishReason;

    @JsonProperty("tool_calls")
    private List<ChatToolCall> toolCalls;

    @JsonProperty("reasoning_content")
    private String reasoningContent;

    @JsonProperty("reasoning_details")
    private JsonNode reasoningDetails;
}
