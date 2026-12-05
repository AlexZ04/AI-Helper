package ru.hits.ai.infrastructure.scheduler;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ru.hits.ai.application.enums.ReminderScheduleType;
import ru.hits.ai.application.enums.ScheduledExecutionStatus;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.utils.ReminderScheduleUtils;
import ru.hits.ai.client.telegram.core.TelegramReminderSender;
import ru.hits.ai.domain.entity.scheduler.ScheduledEvent;
import ru.hits.ai.domain.entity.scheduler.ScheduledEventExecution;
import ru.hits.ai.domain.repository.ScheduledEventExecutionRepository;
import ru.hits.ai.domain.repository.ScheduledEventRepository;

import java.time.Instant;
import java.util.UUID;

/**
 * Выполняет отправку напоминания и обновляет состояние расписания.
 */
@Component
@RequiredArgsConstructor
public class ReminderExecutor {

    private final ScheduledEventRepository eventsRepository;
    private final ScheduledEventExecutionRepository executionsRepository;
    private final TelegramReminderSender telegramSender;
    private final ReminderContentGenerator contentGenerator;

    @Value("${ai-helper.scheduler.max-attempts}")
    private int maxAttempts;

    @Value("${ai-helper.scheduler.retry-delay-seconds}")
    private long retryDelaySeconds;

    @Transactional
    public void execute(UUID eventId) {
        eventsRepository.findLockedById(eventId)
                .filter(ScheduledEvent::isActive)
                .filter(event -> !event.getNextRunAt()
                        .isAfter(Instant.now()))
                .ifPresent(this::deliverEventToUser);
    }

    private void deliverEventToUser(ScheduledEvent event) {
        if (event.getCalendarEvent() != null && (event.getCalendarEvent().getStartsAt() == null
                || !event.getCalendarEvent().getStartsAt().isAfter(Instant.now()))) {
            event.setActive(false).setUpdatedAt(Instant.now());
            return;
        }

        ScheduledEventExecution eventToExecute = executionsRepository.findByEventIdAndScheduledAt(event.getId(), event.getPlannedRunAt())
                .orElseGet(() -> new ScheduledEventExecution()
                        .setEvent(event)
                        .setPlatform(event.getPlatform())
                        .setPlatformUserId(event.getPlatformUserId())
                        .setScheduledAt(event.getPlannedRunAt()));

        if (eventToExecute.getStatus() == ScheduledExecutionStatus.SUCCESS) {
            scheduleNextEvent(event, Instant.now());
            return;
        }

        String eventText = event.getCalendarEvent() == null ? eventToExecute.getDeliveryText() : event.getText();
        if (eventText == null) {
            eventText = contentGenerator.generateTextToRemind(event).orElse(null);
        }
        eventToExecute.setDeliveryText(eventText);

        int responseCode = eventText == null ? 502 : sendEvent(event, eventText);

        Instant finishedAt = Instant.now();
        int attempts = eventToExecute.getAttemptCount() + 1;
        eventToExecute.setAttemptCount(attempts).setExecutedAt(finishedAt);
        event.setUpdatedAt(finishedAt);

        if (responseCode == 0) {
            eventToExecute.setStatus(ScheduledExecutionStatus.SUCCESS).setErrorMessage(null);
            scheduleNextEvent(event, finishedAt);
        } else {
            String error = eventText == null ? "Не удалось сформировать текст напоминания." : "Ошибка доставки. Код: " + responseCode;
            eventToExecute.setStatus(ScheduledExecutionStatus.FAILED).setErrorMessage(error);
            boolean temporary = responseCode == 429 || responseCode >= 500;
            if (temporary && attempts < maxAttempts) {
                event.setNextRunAt(finishedAt.plusSeconds(retryDelaySeconds));
            } else if (temporary) {
                scheduleNextEvent(event, finishedAt);
            } else {
                event.setActive(false);
            }
        }

        executionsRepository.save(eventToExecute);
    }

    private void scheduleNextEvent(ScheduledEvent event, Instant after) {
        if (event.getScheduleType() == ReminderScheduleType.ONCE) {
            event.setActive(false);
            return;
        }

        Instant from = after.isBefore(event.getPlannedRunAt()) ? event.getPlannedRunAt() : after;
        ReminderScheduleUtils.nextOccurrence(event.getCronExpression(), event.getTimezone(), from).ifPresentOrElse(
                next -> event.setPlannedRunAt(next).setNextRunAt(next),
                () -> event.setActive(false));
    }

    private int sendEvent(ScheduledEvent event, String text) {
        if (event.getPlatform() != SessionPlatform.TELEGRAM) {
            return 400;
        }

        try {
            return telegramSender.send(event.getPlatformUserId(), text);
        } catch (RuntimeException failure) {
            return 503;
        }
    }
}
