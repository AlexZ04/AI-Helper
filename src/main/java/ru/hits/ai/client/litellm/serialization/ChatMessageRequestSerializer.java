package ru.hits.ai.client.litellm.serialization;

import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.utils.image.ImageMessageUtils;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

import java.util.LinkedHashMap;
import java.util.Map;

public class ChatMessageRequestSerializer extends ValueSerializer<ChatMessageRequest> {
    @Override
    public void serialize(ChatMessageRequest message, JsonGenerator generator, SerializationContext context) {
        context.writeValue(generator, toApiMessage(message, ImageMessageUtils.apiContent(message)));
    }

    public static Map<String, Object> toApiMessage(ChatMessageRequest message, Object content) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("role", message.getRole());
        if (content != null) result.put("content", content);
        if (message.getToolCalls() != null) result.put("tool_calls", message.getToolCalls());
        if (message.getToolCallId() != null) result.put("tool_call_id", message.getToolCallId());
        if (message.getReasoningContent() != null) result.put("reasoning_content", message.getReasoningContent());
        if (message.getReasoningDetails() != null) result.put("reasoning_details", message.getReasoningDetails());
        return result;
    }
}
