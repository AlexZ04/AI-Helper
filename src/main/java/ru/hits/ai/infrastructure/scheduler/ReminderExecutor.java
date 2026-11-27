package ru.hits.ai.infrastructure.scheduler;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ru.hits.ai.application.enums.ScheduledExecutionStatus;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.client.telegram.core.TelegramReminderSender;
import ru.hits.ai.domain.entity.scheduler.ScheduledEvent;
import ru.hits.ai.domain.entity.scheduler.ScheduledEventExecution;
import ru.hits.ai.domain.repository.ScheduledEventExecutionRepository;
import ru.hits.ai.domain.repository.ScheduledEventRepository;

import java.time.Instant;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class ReminderExecutor {

    private final ScheduledEventRepository eventsRepository;
    private final ScheduledEventExecutionRepository executionsRepository;
    private final TelegramReminderSender telegramSender;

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
        ScheduledEventExecution execution = executionsRepository.findFirstByEventIdOrderByScheduledAtDesc(event.getId())
                .orElseGet(() -> new ScheduledEventExecution()
                        .setEvent(event)
                        .setPlatform(event.getPlatform())
                        .setPlatformUserId(event.getPlatformUserId())
                        .setScheduledAt(event.getNextRunAt()));

        int responseCode = sendEvent(event);
        Instant finishedAt = Instant.now();
        int attempts = execution.getAttemptCount() + 1;
        execution.setAttemptCount(attempts).setExecutedAt(finishedAt);
        event.setUpdatedAt(finishedAt);

        if (responseCode == 0) {
            execution.setStatus(ScheduledExecutionStatus.SUCCESS).setErrorMessage(null);
            event.setActive(false);
        } else {
            execution.setStatus(ScheduledExecutionStatus.FAILED).setErrorMessage("Ошибка доставки. Код: " + responseCode);
            if ((responseCode == 429 || responseCode >= 500) && attempts < maxAttempts) {
                event.setNextRunAt(finishedAt.plusSeconds(retryDelaySeconds));
            } else {
                event.setActive(false);
            }
        }

        executionsRepository.save(execution);
    }

    private int sendEvent(ScheduledEvent event) {
        if (event.getPlatform() != SessionPlatform.TELEGRAM) {
            return 400;
        }

        try {
            return telegramSender.send(event.getPlatformUserId(), event.getText());
        } catch (RuntimeException failure) {
            return 503;
        }
    }
}
