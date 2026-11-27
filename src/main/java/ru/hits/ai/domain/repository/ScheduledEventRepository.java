package ru.hits.ai.domain.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import ru.hits.ai.domain.entity.scheduler.ScheduledEvent;
import ru.hits.ai.application.enums.SessionPlatform;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ScheduledEventRepository extends JpaRepository<ScheduledEvent, UUID> {

    List<ScheduledEvent> findByActiveTrueAndNextRunAtLessThanEqualOrderByNextRunAtAscIdAsc(Instant now, Pageable pageable);

    Slice<ScheduledEvent> findByPlatformAndPlatformUserIdOrderByCreatedAtDescIdAsc(
            SessionPlatform platform, String platformUserId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ScheduledEvent> findLockedByIdAndPlatformAndPlatformUserId(UUID id, SessionPlatform platform, String platformUserId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ScheduledEvent> findLockedById(UUID id);
}
