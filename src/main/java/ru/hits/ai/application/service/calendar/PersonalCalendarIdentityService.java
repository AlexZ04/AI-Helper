package ru.hits.ai.application.service.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.scheduler.ReminderRecipientService;
import ru.hits.ai.client.calendar.PersonalCalendarException;
import ru.hits.ai.client.cli.conversation.CliSessionService;
import ru.hits.ai.domain.repository.TrustedPlatformUserRepository;

@Service
@RequiredArgsConstructor
public class PersonalCalendarIdentityService {

    private final TrustedPlatformUserRepository trustedUsers;
    private final ReminderRecipientService recipients;

    public String subject(ToolExecutionContext context) {
        return subject(context.getPlatform(), context.getPlatformUserId());
    }

    public String subject(SessionPlatform platform, String userId) {
        if (platform == SessionPlatform.TELEGRAM && userId != null && userId.matches("[1-9][0-9]{0,15}")
                && trustedUsers.existsByPlatformAndPlatformUserId(SessionPlatform.TELEGRAM, userId)) {
            return "telegram:" + userId;
        }
        if (platform == SessionPlatform.CLI && CliSessionService.LOCAL_USER_ID.equals(userId)) {
            return recipients.findOwnerTelegramUserId().map(id -> "telegram:" + id)
                    .orElseThrow(() -> new PersonalCalendarException("Сначала подтверди Telegram-профиль для CLI."));
        }
        throw new PersonalCalendarException("Для подключения личного календаря сначала авторизуйся в боте.");
    }
}
