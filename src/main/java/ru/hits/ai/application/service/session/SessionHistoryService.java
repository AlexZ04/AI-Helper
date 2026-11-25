package ru.hits.ai.application.service.session;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import ru.hits.ai.application.enums.AiModel;
import ru.hits.ai.application.enums.MessageRole;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.litellm.ChatToolCall;
import ru.hits.ai.application.models.session.SessionContext;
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
    private final SessionService sessionService;

    @Transactional(propagation = Propagation.MANDATORY)
    public SessionContext loadHistoryForUpdate(UUID sessionId) {
        Session session = sessionRepository.findLockedById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Сессия не найдена: " + sessionId));
        String modelAlias = sessionService.resolveModel(session);
        List<SessionMessage> history = messageRepository.findAllBySessionIdOrderBySequenceNumberAsc(sessionId);
        int nativeHistoryStart = history.size();
        while (nativeHistoryStart > 0 && modelAlias.equals(getStoredModel(history.get(nativeHistoryStart - 1)))) {
            nativeHistoryStart--;
        }

        List<ChatMessageRequest> messages = new ArrayList<>();
        if (nativeHistoryStart > 0) {
            List<ChatMessageRequest> transcript = history.subList(0, nativeHistoryStart).stream()
                    .filter(message -> StringUtils.hasText(message.getContent()))
                    .map(message -> AgentMessageUtils.createMessage(message.getRole().toApiValue(), message.getContent()))
                    .toList();
            messages.add(AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(),
                    "История диалога до смены модели (переписка в JSON):\n" + objectMapper.writeValueAsString(transcript)));
        }
        history.subList(nativeHistoryStart, history.size()).stream().map(this::toChatMessage).forEach(messages::add);
        return new SessionContext(modelAlias, List.copyOf(messages), history.size());
    }

    private String getStoredModel(SessionMessage message) {
        return message.getModelAlias() == null ? AiModel.DEEPSEEK_FLASH.getAlias() : message.getModelAlias();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void appendMessages(UUID sessionId, SessionContext context, List<ChatMessageRequest> messages) {
        Session session = sessionRepository.getReferenceById(sessionId);
        List<SessionMessage> newMessages = new ArrayList<>(messages.size());
        Instant currentTime = Instant.now();

        long sequenceNumber = context.getStoredMessageCount();
        for (ChatMessageRequest message : messages) {
            newMessages.add(createNewSessionMessage(session, message, ++sequenceNumber, currentTime, context.getModelAlias()));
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

    private SessionMessage createNewSessionMessage(Session session, ChatMessageRequest message, long sequenceNumber, Instant currentTime, String modelAlias) {
        return new SessionMessage()
                .setSession(session)
                .setSequenceNumber(sequenceNumber)
                .setModelAlias(modelAlias)
                .setRole(MessageRole.fromApiValue(message.getRole()))
                .setContent(message.getContent())
                .setToolCalls(message.getToolCalls() == null ? null : objectMapper.writeValueAsString(message.getToolCalls()))
                .setToolCallId(message.getToolCallId())
                .setReasoningContent(message.getReasoningContent())
                .setReasoningDetails(message.getReasoningDetails() == null ? null : message.getReasoningDetails().toString())
                .setCreatedAt(currentTime);
    }
}
