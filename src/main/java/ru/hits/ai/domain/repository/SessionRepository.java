package ru.hits.ai.domain.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import ru.hits.ai.domain.entity.session.Session;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SessionRepository extends JpaRepository<Session, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Session> findLockedById(UUID id);

    List<Session> findAllByOrderByUpdatedAtDescIdAsc(Pageable pageable);

    Slice<Session> findByTitleIgnoreCaseOrderByCreatedAtDescIdAsc(String title, Pageable pageable);
}
