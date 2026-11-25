package ru.hits.ai.application.service.session;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.hits.ai.application.enums.MessageRole;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.litellm.ChatToolCall;
import ru.hits.ai.application.utils.AgentMessageUtils;
import ru.hits.ai.domain.entity.session.Session;
import ru.hits.ai.domain.entity.session.SessionMessage;
import ru.hits.ai.domain.repository.SessionMessageRepository;
import ru.hits.ai.domain.repository.SessionRepository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SessionHistoryService {

    private static final TypeReference<List<ChatToolCall>> TOOL_CALLS_TYPE = new TypeReference<>() {};

    private final SessionRepository sessionRepository;
    private final SessionMessageRepository messageRepository;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.MANDATORY)
    public List<ChatMessageRequest> loadHistoryForUpdate(UUID sessionId) {
        sessionRepository.findLockedById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Сессия не найдена: " + sessionId));

        return messageRepository.findAllBySessionIdOrderBySequenceNumberAsc(sessionId).stream()
                .map(this::toChatMessage)
                .toList();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void appendMessages(UUID sessionId, long previousMessageCount, List<ChatMessageRequest> messages) {
        Session session = sessionRepository.getReferenceById(sessionId);
        List<SessionMessage> newMessages = new ArrayList<>(messages.size());
        Instant currentTime = Instant.now();

        long sequenceNumber = previousMessageCount;
        for (ChatMessageRequest message : messages) {
            newMessages.add(createNewSessionMessage(session, message, ++sequenceNumber, currentTime));
        }
        messageRepository.saveAll(newMessages);
        session.setUpdatedAt(currentTime);
    }

    private ChatMessageRequest toChatMessage(SessionMessage storedMessage) {
        ChatMessageRequest message = AgentMessageUtils.createMessage(storedMessage.getRole().toApiValue(), storedMessage.getContent());
        if (storedMessage.getToolCalls() != null) {
            message.setToolCalls(objectMapper.readValue(storedMessage.getToolCalls(), TOOL_CALLS_TYPE));
        }

        message.setToolCallId(storedMessage.getToolCallId());
        message.setReasoningContent(storedMessage.getReasoningContent());
        if (storedMessage.getReasoningDetails() != null) {
            message.setReasoningDetails(objectMapper.readTree(storedMessage.getReasoningDetails()));
        }
        return message;
    }

    private SessionMessage createNewSessionMessage(Session session, ChatMessageRequest message, long sequenceNumber, Instant currentTime) {
        return new SessionMessage()
                .setSession(session)
                .setSequenceNumber(sequenceNumber)
                .setRole(MessageRole.fromApiValue(message.getRole()))
                .setContent(message.getContent())
                .setToolCalls(message.getToolCalls() == null ? null : objectMapper.writeValueAsString(message.getToolCalls()))
                .setToolCallId(message.getToolCallId())
                .setReasoningContent(message.getReasoningContent())
                .setReasoningDetails(message.getReasoningDetails() == null ? null : message.getReasoningDetails().toString())
                .setCreatedAt(currentTime);
    }
}
