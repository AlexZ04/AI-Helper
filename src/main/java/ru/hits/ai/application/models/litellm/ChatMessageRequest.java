package ru.hits.ai.application.models.litellm;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import tools.jackson.databind.JsonNode;

import java.util.List;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ChatMessageRequest {

    private String role;
    private String content;

    @JsonProperty("tool_calls")
    private List<ChatToolCall> toolCalls;

    @JsonProperty("tool_call_id")
    private String toolCallId;

    @JsonProperty("reasoning_content")
    private String reasoningContent;

    @JsonProperty("reasoning_details")
    private JsonNode reasoningDetails;
}
