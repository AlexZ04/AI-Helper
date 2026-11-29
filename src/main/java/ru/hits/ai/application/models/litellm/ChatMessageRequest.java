package ru.hits.ai.application.models.litellm;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.ToString;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.annotation.JsonSerialize;
import ru.hits.ai.application.models.image.ChatImage;
import ru.hits.ai.client.litellm.serialization.ChatMessageRequestSerializer;

import java.util.List;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonSerialize(using = ChatMessageRequestSerializer.class)
public class ChatMessageRequest {

    private String role;
    private String content;

    @ToString.Exclude
    private List<ChatImage> images = List.of();

    @JsonProperty("tool_calls")
    private List<ChatToolCall> toolCalls;

    @JsonProperty("tool_call_id")
    private String toolCallId;

    @JsonProperty("reasoning_content")
    private String reasoningContent;

    @JsonProperty("reasoning_details")
    private JsonNode reasoningDetails;

    public boolean isEmpty() {
        return (content == null || content.isBlank()) && (images == null || images.isEmpty());
    }
}
