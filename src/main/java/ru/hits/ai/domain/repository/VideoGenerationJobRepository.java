package ru.hits.ai.domain.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import ru.hits.ai.application.enums.VideoJobStatus;
import ru.hits.ai.domain.entity.video.VideoGenerationJob;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VideoGenerationJobRepository extends JpaRepository<VideoGenerationJob, UUID> {

    List<VideoGenerationJob> findByStatusAndNextPollAtLessThanEqualOrderByNextPollAtAsc(VideoJobStatus status, Instant now, Pageable pageable);

    Optional<VideoGenerationJob> findFirstByOwnerIdAndStatusOrderByCreatedAtDesc(String ownerId, VideoJobStatus status);

    List<VideoGenerationJob> findByOwnerIdOrderByCreatedAtDesc(String ownerId, Pageable pageable);

    Optional<VideoGenerationJob> findByIdAndOwnerId(UUID id, String ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<VideoGenerationJob> findLockedById(UUID id);
}
