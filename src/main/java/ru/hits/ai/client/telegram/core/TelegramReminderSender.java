package ru.hits.ai.client.telegram.core;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.client.telegram.service.TelegramAccessService;

/**
 * Доставляет запланированные напоминания получателям в Telegram.
 */
@Component
@RequiredArgsConstructor
public class TelegramReminderSender {

    private final TelegramClient client;
    private final TelegramAccessService accessService;

    public int send(String platformUserId, String text) {
        long userId = Long.parseLong(platformUserId);
        if (!accessService.isUserTrusted(userId)) {
            return 403;
        }
        return client.sendReminder(userId, text);
    }
}
