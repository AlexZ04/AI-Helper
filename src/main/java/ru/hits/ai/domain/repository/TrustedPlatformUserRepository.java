package ru.hits.ai.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.domain.entity.telegramlogin.TrustedPlatformUser;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TrustedPlatformUserRepository extends JpaRepository<TrustedPlatformUser, UUID> {

    boolean existsByPlatformAndPlatformUserId(SessionPlatform platform, String platformUserId);

    Optional<TrustedPlatformUser> findByPlatformAndPlatformUserId(SessionPlatform platform, String platformUserId);

    List<TrustedPlatformUser> findByPlatform(SessionPlatform platform);
}
