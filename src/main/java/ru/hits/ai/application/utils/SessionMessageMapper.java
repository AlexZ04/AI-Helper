package ru.hits.ai.application.utils;

import lombok.experimental.UtilityClass;
import ru.hits.ai.application.enums.MessageRole;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.litellm.ChatToolCall;
import ru.hits.ai.application.utils.image.ImageMessageUtils;
import ru.hits.ai.domain.entity.session.Session;
import ru.hits.ai.domain.entity.session.SessionMessage;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;

/**
 * Преобразует сообщения между историей сессии и форматом запросов к модели.
 */
@UtilityClass
public class SessionMessageMapper {
    private final TypeReference<List<ChatToolCall>> TOOL_CALLS_TYPE = new TypeReference<>() {};

    public SessionMessage toEntity(ObjectMapper mapper, Session session, ChatMessageRequest message,
                                   long sequenceNumber, Instant createdAt, String modelAlias) {
        return new SessionMessage()
                .setSession(session)
                .setSequenceNumber(sequenceNumber)
                .setModelAlias(modelAlias)
                .setRole(MessageRole.fromApiValue(message.getRole()))
                .setContent(message.getContent())
                .setImages(ImageMessageUtils.serializeImages(mapper, message))
                .setToolCalls(message.getToolCalls() == null ? null : mapper.writeValueAsString(message.getToolCalls()))
                .setToolCallId(message.getToolCallId())
                .setReasoningContent(message.getReasoningContent())
                .setReasoningDetails(message.getReasoningDetails() == null ? null : message.getReasoningDetails().toString())
                .setCreatedAt(createdAt);
    }

    public ChatMessageRequest toRequest(ObjectMapper mapper, SessionMessage stored) {
        ChatMessageRequest message = ImageMessageUtils.restoreMessage(mapper, stored);
        if (stored.getToolCalls() != null) message.setToolCalls(mapper.readValue(stored.getToolCalls(), TOOL_CALLS_TYPE));
        message.setToolCallId(stored.getToolCallId());
        message.setReasoningContent(stored.getReasoningContent());
        if (stored.getReasoningDetails() != null) message.setReasoningDetails(mapper.readTree(stored.getReasoningDetails()));
        return message;
    }

    public ChatMessageRequest toTextMessage(SessionMessage stored) {
        return AgentMessageUtils.createMessage(stored.getRole().toApiValue(), ImageMessageUtils.historyText(stored));
    }

    public List<ChatMessageRequest> restoreAttachments(ObjectMapper mapper, List<SessionMessage> history) {
        return ImageMessageUtils.restoreAttachments(mapper, history);
    }

    public List<ChatMessageRequest> restoreGeneratedAttachments(ObjectMapper mapper, List<SessionMessage> history) {
        return ImageMessageUtils.restoreGeneratedAttachments(mapper, history);
    }
}
