package ru.hits.ai.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.hits.ai.domain.entity.scheduler.ScheduledEventExecution;

import java.util.Optional;
import java.util.UUID;

public interface ScheduledEventExecutionRepository extends JpaRepository<ScheduledEventExecution, UUID> {

    Optional<ScheduledEventExecution> findFirstByEventIdOrderByScheduledAtDesc(UUID eventId);
}
