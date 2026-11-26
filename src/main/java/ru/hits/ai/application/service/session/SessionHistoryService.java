package ru.hits.ai.application.service.session;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.hits.ai.application.enums.MessageRole;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.session.SessionHistory;
import ru.hits.ai.domain.entity.session.ContextCompaction;
import ru.hits.ai.domain.entity.session.Session;
import ru.hits.ai.domain.entity.session.SessionMessage;
import ru.hits.ai.domain.repository.ContextCompactionRepository;
import ru.hits.ai.domain.repository.SessionMessageRepository;
import ru.hits.ai.domain.repository.SessionRepository;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SessionHistoryService {

    private final SessionRepository sessionRepository;
    private final SessionMessageRepository messageRepository;
    private final ContextCompactionRepository compactionRepository;
    private final ObjectMapper objectMapper;
    private final SessionService sessionService;

    @Transactional(propagation = Propagation.MANDATORY)
    public SessionHistory loadHistoryForUpdate(UUID sessionId) {
        Session session = sessionRepository.findLockedById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Сессия не найдена: " + sessionId));
        ContextCompaction compaction = findLatestCompaction(sessionId).orElse(null);

        long compactedSequence = compaction == null ? 0 : compaction.getLastSequenceNumber();
        List<SessionMessage> messages = messageRepository.findAllBySessionIdAndSequenceNumberGreaterThanOrderBySequenceNumberAsc(
                sessionId, compactedSequence);
        long lastSequenceNumber = messages.isEmpty() ? compactedSequence : messages.getLast().getSequenceNumber();

        return new SessionHistory(sessionService.resolveModel(session), compaction, lastSequenceNumber, List.copyOf(messages));
    }

    Optional<ContextCompaction> findLatestCompaction(UUID sessionId) {
        return compactionRepository.findFirstBySessionIdOrderByLastSequenceNumberDesc(sessionId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void appendMessages(UUID sessionId, String modelAlias, long lastSequenceNumber, List<ChatMessageRequest> messages) {
        Session session = sessionRepository.getReferenceById(sessionId);
        List<SessionMessage> newMessages = new ArrayList<>(messages.size());
        Instant currentTime = Instant.now();

        long sequenceNumber = lastSequenceNumber;
        for (ChatMessageRequest message : messages) {
            newMessages.add(createNewSessionMessage(session, message, ++sequenceNumber, currentTime, modelAlias));
        }
        messageRepository.saveAll(newMessages);
        session.setUpdatedAt(currentTime);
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
