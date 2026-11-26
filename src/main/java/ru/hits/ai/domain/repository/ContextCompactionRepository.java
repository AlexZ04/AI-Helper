package ru.hits.ai.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.hits.ai.domain.entity.session.ContextCompaction;

import java.util.Optional;
import java.util.UUID;

public interface ContextCompactionRepository extends JpaRepository<ContextCompaction, UUID> {

    Optional<ContextCompaction> findFirstBySessionIdOrderByLastSequenceNumberDesc(UUID sessionId);
}
