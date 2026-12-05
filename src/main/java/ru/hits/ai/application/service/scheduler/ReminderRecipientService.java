package ru.hits.ai.application.service.scheduler;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.identity.CliTelegramVerificationService;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Определяет Telegram-получателя для напоминаний, созданных из Telegram или CLI.
 */
@Service
@RequiredArgsConstructor
public class ReminderRecipientService {

    private static final Pattern TELEGRAM_USER_ID = Pattern.compile("[1-9][0-9]{0,15}");

    private final CliTelegramVerificationService verification;

    public Optional<String> resolveTelegramUserId(ToolExecutionContext context) {
        String userId = context.getPlatformUserId();
        if (context.getPlatform() == SessionPlatform.TELEGRAM) {
            return isTelegramUserId(userId) ? Optional.of(userId) : Optional.empty();
        }
        if (context.getPlatform() != SessionPlatform.CLI) {
            return Optional.empty();
        }
        return findOwnerTelegramUserId();
    }

    public Optional<String> findOwnerTelegramUserId() {
        return verification.findVerifiedTelegramUserId();
    }

    private boolean isTelegramUserId(String userId) {
        return userId != null && TELEGRAM_USER_ID.matcher(userId).matches();
    }
}
