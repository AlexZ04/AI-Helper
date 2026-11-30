package ru.hits.ai.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.hits.ai.application.enums.ScheduledExecutionStatus;
import ru.hits.ai.domain.entity.scheduler.ScheduledEventExecution;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ScheduledEventExecutionRepository extends JpaRepository<ScheduledEventExecution, UUID> {

    Optional<ScheduledEventExecution> findByEventIdAndScheduledAt(UUID eventId, Instant scheduledAt);

    boolean existsByEventIdAndStatus(UUID eventId, ScheduledExecutionStatus status);
}
