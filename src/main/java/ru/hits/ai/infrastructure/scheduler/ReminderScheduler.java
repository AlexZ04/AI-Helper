package ru.hits.ai.infrastructure.scheduler;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ru.hits.ai.domain.entity.scheduler.ScheduledEvent;
import ru.hits.ai.domain.repository.ScheduledEventRepository;

import java.time.Instant;
import java.util.UUID;

@Component
@EnableScheduling
@RequiredArgsConstructor
public class ReminderScheduler {

    private static final int BATCH_SIZE = 20;

    private final ScheduledEventRepository repository;
    private final ReminderExecutor executor;

    @Scheduled(fixedDelayString = "${ai-helper.scheduler.poll-delay}")
    public void poll() {
        var dueEvents = repository.findByActiveTrueAndNextRunAtLessThanEqualOrderByNextRunAtAscIdAsc(
                Instant.now(), PageRequest.ofSize(BATCH_SIZE));
        for (ScheduledEvent event : dueEvents) {
            UUID eventId = event.getId();
            try {
                executor.execute(eventId);
            } catch (RuntimeException ignored) {

            }
        }
    }
}
