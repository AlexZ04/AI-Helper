package ru.hits.ai.application.service.scheduler;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.domain.repository.TrustedPlatformUserRepository;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ReminderRecipientService {

    private static final Pattern TELEGRAM_USER_ID = Pattern.compile("[1-9][0-9]{0,15}");

    private final TrustedPlatformUserRepository trustedUsers;

    @Value("${ai-helper.cli.telegram-user-id:}")
    private String ownerTelegramUserId;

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
        String configured = ownerTelegramUserId;
        if (isTelegramUserId(configured)) {
            return Optional.of(configured);
        }
        List<String> trusted = trustedUsers.findByPlatform(SessionPlatform.TELEGRAM).stream()
                .map(user -> user.getPlatformUserId())
                .filter(this::isTelegramUserId)
                .toList();
        return trusted.size() == 1 ? Optional.of(trusted.getFirst()) : Optional.empty();
    }

    private boolean isTelegramUserId(String userId) {
        return userId != null && TELEGRAM_USER_ID.matcher(userId).matches();
    }
}
