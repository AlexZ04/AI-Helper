package ru.hits.ai.application.utils;

import lombok.experimental.UtilityClass;
import ru.hits.ai.application.enums.MessageRole;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.litellm.ChatMessageResponse;

@UtilityClass
public class AgentMessageUtils {

    public ChatMessageRequest createMessage(String role, String content) {
        ChatMessageRequest message = new ChatMessageRequest();
        message.setRole(role);
        message.setContent(content);
        return message;
    }

    public ChatMessageRequest createAssistantMessage(ChatMessageResponse response) {
        ChatMessageRequest message = createMessage(MessageRole.ASSISTANT.toApiValue(), response.getContent());
        message.setToolCalls(response.getToolCalls());
        message.setReasoningContent(response.getReasoningContent());
        message.setReasoningDetails(response.getReasoningDetails());
        return message;
    }
}
