package ru.hits.ai.client.telegram.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.domain.entity.telegramlogin.TelegramLoginAttempt;
import ru.hits.ai.domain.entity.telegramlogin.TrustedPlatformUser;
import ru.hits.ai.domain.repository.TelegramLoginAttemptRepository;
import ru.hits.ai.domain.repository.TrustedPlatformUserRepository;

import java.time.Instant;

/**
 * Проверяет доступ к агенту и регистрирует доверенных пользователей Telegram.
 */
@Service
@RequiredArgsConstructor
public class TelegramAccessService {

    private final TrustedPlatformUserRepository trustedUsersRepository;
    private final TelegramLoginAttemptRepository loginAttemptsRepository;

    public boolean isUserTrusted(long userId) {
        return trustedUsersRepository.existsByPlatformAndPlatformUserId(SessionPlatform.TELEGRAM, Long.toString(userId));
    }

    @Transactional
    public boolean isAttemptCounted(long userId, int maxAttempts, int windowSeconds) {
        TelegramLoginAttempt loginAttempt = loginAttemptsRepository.findByUserId(userId)
                .orElse(null);
        Instant currentTime = Instant.now();

        if (loginAttempt == null) {
            loginAttempt = new TelegramLoginAttempt()
                    .setUserId(userId)
                    .setExpiresAt(currentTime.plusSeconds(windowSeconds));
            loginAttemptsRepository.save(loginAttempt);
            return true;
        }

        return loginAttempt.isAttemptCounted(currentTime, maxAttempts, windowSeconds);
    }

    @Transactional
    public void grantAccessByUserId(long userId) {
        if (!isUserTrusted(userId)) {
            TrustedPlatformUser trustedUser = new TrustedPlatformUser()
                    .setPlatform(SessionPlatform.TELEGRAM)
                    .setPlatformUserId(Long.toString(userId));
            trustedUsersRepository.save(trustedUser);
        }

        loginAttemptsRepository.deleteById(userId);
    }

}
