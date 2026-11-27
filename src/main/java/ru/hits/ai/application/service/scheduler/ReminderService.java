package ru.hits.ai.application.service.scheduler;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.domain.entity.scheduler.ScheduledEvent;
import ru.hits.ai.domain.repository.ScheduledEventRepository;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class ReminderService {

    private final ScheduledEventRepository repository;

    public ScheduledEvent scheduleForTelegram(String platformUserId, Instant scheduledAt, String text) {
        Instant currentTime = Instant.now();

        return repository.save(new ScheduledEvent()
                .setPlatform(SessionPlatform.TELEGRAM)
                .setPlatformUserId(platformUserId)
                .setText(text)
                .setNextRunAt(scheduledAt)
                .setActive(true)
                .setCreatedAt(currentTime)
                .setUpdatedAt(currentTime));
    }
}
