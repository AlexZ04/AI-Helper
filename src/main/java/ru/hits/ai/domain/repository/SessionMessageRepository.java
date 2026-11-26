package ru.hits.ai.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.hits.ai.domain.entity.session.SessionMessage;

import java.util.List;
import java.util.UUID;

public interface SessionMessageRepository extends JpaRepository<SessionMessage, UUID> {

    List<SessionMessage> findAllBySessionIdAndSequenceNumberGreaterThanOrderBySequenceNumberAsc(UUID sessionId, long sequenceNumber);
}
