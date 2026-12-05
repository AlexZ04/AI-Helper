package ru.hits.ai.application.service.identity;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.client.telegram.core.TelegramClient;
import ru.hits.ai.domain.entity.telegramlogin.TrustedPlatformUser;
import ru.hits.ai.domain.repository.TrustedPlatformUserRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Отправляет и проверяет код, подтверждающий Telegram-профиль для CLI.
 */
@Service
@RequiredArgsConstructor
public class CliTelegramVerificationService {

    private static final Pattern TELEGRAM_ID = Pattern.compile("[1-9][0-9]{0,15}");
    private static final Duration CODE_LIFETIME = Duration.ofMinutes(5);
    private static final Duration SEND_INTERVAL = Duration.ofMinutes(1);
    private static final int MAX_ATTEMPTS = 5;

    private final TrustedPlatformUserRepository trustedUsers;
    private final TelegramClient telegram;
    private final SecureRandom random = new SecureRandom();

    @Value("${ai-helper.cli.telegram-user-id:}")
    private String telegramUserId;

    private UUID codeOwner;
    private byte[] code;
    private Instant expiresAt;
    private Instant nextSendAt = Instant.MIN;
    private int attempts;

    public Optional<String> findVerifiedTelegramUserId() {
        return findRecipient().filter(user -> user.getCliVerifiedAt() != null).map(TrustedPlatformUser::getPlatformUserId);
    }

    public synchronized String requestCode() {
        var recipient = findRecipient().orElseThrow(() -> new IllegalStateException(
                "Укажите CLI_TELEGRAM_USER_ID и авторизуйтесь в боте. Если авторизованный пользователь один, ID можно не указывать."));
        Instant now = Instant.now();
        if (recipient.getId().equals(codeOwner) && hasPendingCode()) {
            return recipient.getPlatformUserId();
        }
        if (now.isBefore(nextSendAt)) {
            throw new IllegalStateException("Запросить новый код можно через минуту после предыдущего запроса.");
        }

        clearCode();
        nextSendAt = now.plus(SEND_INTERVAL);
        String digits = generateCode();
        if (!telegram.sendVerificationCode(Long.parseLong(recipient.getPlatformUserId()), digits)) {
            throw new IllegalStateException("Не удалось отправить код. Проверьте токен бота и откройте с ним личный чат.");
        }

        codeOwner = recipient.getId();
        code = digits.getBytes(StandardCharsets.US_ASCII);
        expiresAt = Instant.now().plus(CODE_LIFETIME);
        return recipient.getPlatformUserId();
    }

    public synchronized boolean hasPendingCode() {
        return code != null && Instant.now().isBefore(expiresAt);
    }

    public synchronized boolean verify(String suppliedCode) {
        if (!hasPendingCode()) {
            clearCode();
            return false;
        }

        attempts++;
        String digits = suppliedCode.strip();
        if (!digits.matches("[0-9]{6}") || !MessageDigest.isEqual(code, digits.getBytes(StandardCharsets.US_ASCII))) {
            if (attempts >= MAX_ATTEMPTS) {
                nextSendAt = Instant.now().plus(SEND_INTERVAL);
                clearCode();
            }
            return false;
        }

        var recipient = findRecipient().filter(user -> user.getId().equals(codeOwner));
        clearCode();
        if (recipient.isEmpty()) {
            return false;
        }

        trustedUsers.save(recipient.get().setCliVerifiedAt(Instant.now()));
        return true;
    }

    private String generateCode() {
        return String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
    }

    private Optional<TrustedPlatformUser> findRecipient() {
        if (telegramUserId != null && !telegramUserId.isBlank()) {
            String id = telegramUserId.strip();
            return TELEGRAM_ID.matcher(id).matches()
                    ? trustedUsers.findByPlatformAndPlatformUserId(SessionPlatform.TELEGRAM, id) : Optional.empty();
        }
        var users = trustedUsers.findByPlatform(SessionPlatform.TELEGRAM);
        return users.size() == 1 && TELEGRAM_ID.matcher(users.getFirst().getPlatformUserId()).matches()
                ? Optional.of(users.getFirst()) : Optional.empty();
    }

    private void clearCode() {
        if (code != null) {
            java.util.Arrays.fill(code, (byte) 0);
        }
        codeOwner = null;
        code = null;
        expiresAt = null;
        attempts = 0;
    }
}
