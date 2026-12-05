package ru.hits.ai.application.service.scheduler;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.hits.ai.application.enums.ReminderContentType;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.scheduler.ReminderPatch;
import ru.hits.ai.application.models.scheduler.ReminderTiming;
import ru.hits.ai.domain.entity.scheduler.ScheduledEvent;
import ru.hits.ai.domain.repository.ScheduledEventRepository;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Создаёт, изменяет, отключает и показывает напоминания пользователя.
 */
@Service
@RequiredArgsConstructor
public class ReminderManagementService {

    private final ScheduledEventRepository repository;
    private final ReminderScheduleResolver scheduleResolver;

    public ScheduledEvent createReminder(String platformUserId, ReminderPatch patch) {
        Instant now = Instant.now();
        ScheduledEvent event = initializeTelegramReminder(platformUserId, now);
        applyReminderPatch(event, patch, now, true);
        return repository.save(event);
    }

    public Slice<ScheduledEvent> listRemindersForRecipient(String platformUserId, int page) {
        if (page < 0 || page > 10_000) {
            throw new IllegalArgumentException("Номер страницы должен быть от 0 до 10000.");
        }
        return repository.findByPlatformAndPlatformUserIdAndCalendarEventIsNullOrderByCreatedAtDescIdAsc(
                SessionPlatform.TELEGRAM, platformUserId, PageRequest.of(page, 10));
    }

    @Transactional(noRollbackFor = IllegalArgumentException.class)
    public Optional<ScheduledEvent> updateActiveReminder(String platformUserId, UUID id, ReminderPatch patch) {
        return findLockedActiveReminderForRecipient(platformUserId, id).map(event -> {
            applyReminderPatch(event, patch, Instant.now(), false);
            return event;
        });
    }

    @Transactional
    public boolean disableActiveReminder(String platformUserId, UUID id) {
        return findLockedActiveReminderForRecipient(platformUserId, id).map(event -> {
            event.setActive(false).setUpdatedAt(Instant.now());
            return true;
        }).orElse(false);
    }

    private Optional<ScheduledEvent> findLockedActiveReminderForRecipient(String platformUserId, UUID id) {
        return repository.findLockedByIdAndPlatformAndPlatformUserIdAndCalendarEventIsNull(id, SessionPlatform.TELEGRAM, platformUserId)
                .filter(ScheduledEvent::isActive);
    }

    private ScheduledEvent initializeTelegramReminder(String platformUserId, Instant now) {
        return new ScheduledEvent().setPlatform(SessionPlatform.TELEGRAM).setPlatformUserId(platformUserId)
                .setCreatedAt(now).setUpdatedAt(now).setActive(true);
    }

    private void applyReminderPatch(ScheduledEvent event, ReminderPatch patch, Instant now, boolean isNew) {
        ReminderContentType type = patch.getContentType() == null ? event.getContentType()
                : ReminderContentType.valueOf(patch.getContentType().toUpperCase(Locale.ROOT));
        String title = resolveTextField(patch.getTitle(), event.getTitle(), 255);
        String text = resolveTextField(patch.getText(), event.getText(), type == ReminderContentType.TEXT_AND_PROMPT ? 2000 : 4096);
        String prompt = resolveTextField(patch.getPrompt(), event.getPrompt(), 2000);

        if (type != ReminderContentType.PROMPT && text.isBlank()) {
            throw new IllegalArgumentException("Укажи текст напоминания.");
        }
        if (type != ReminderContentType.TEXT && prompt.isBlank()) {
            throw new IllegalArgumentException("Укажи промпт для генерации напоминания.");
        }

        boolean scheduleChanged = isNew || patch.getScheduleType() != null || patch.getTimezone() != null
                || patch.getScheduledAt() != null || patch.getLocalTime() != null
                || patch.getDayOfWeek() != null || patch.getCronExpression() != null;
        if (scheduleChanged) {
            ReminderTiming timing = scheduleResolver.resolveSchedule(patch, event, now);
            event.setScheduleType(timing.getType()).setTimezone(timing.getTimezone()).setCronExpression(timing.getCronExpression())
                    .setNextRunAt(timing.getNextOccurrence()).setPlannedRunAt(timing.getNextOccurrence());
        }

        event.setContentType(type).setTitle(title.isEmpty() ? null : title)
                .setText(type == ReminderContentType.PROMPT ? "" : text)
                .setPrompt(type == ReminderContentType.TEXT ? null : prompt)
                .setUpdatedAt(now);
    }

    private String resolveTextField(String supplied, String current, int maxLength) {
        String text = supplied == null ? current : supplied;
        if (text == null) {
            return "";
        }
        String normalized = text.strip();
        if (normalized.length() > maxLength || normalized.indexOf(0) >= 0) {
            throw new IllegalArgumentException("Длина поля должна быть не больше " + maxLength + " символов.");
        }
        return normalized;
    }
}
