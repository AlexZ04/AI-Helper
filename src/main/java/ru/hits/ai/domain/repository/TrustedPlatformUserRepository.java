package ru.hits.ai.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.hits.ai.client.telegram.common.enums.Platform;
import ru.hits.ai.domain.entity.telegramlogin.TrustedPlatformUser;

import java.util.UUID;

public interface TrustedPlatformUserRepository extends JpaRepository<TrustedPlatformUser, UUID> {

    boolean existsByPlatformAndPlatformUserId(Platform platform, String platformUserId);
}
