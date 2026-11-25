package ru.hits.ai.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.domain.entity.session.ActiveSession;

import java.util.Optional;
import java.util.UUID;

public interface ActiveSessionRepository extends JpaRepository<ActiveSession, UUID> {

    Optional<ActiveSession> findByPlatformAndPlatformUserId(SessionPlatform platform, String platformUserId);
}
