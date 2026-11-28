package ru.hits.ai.infrastructure.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ru.hits.ai.application.enums.NbaTeam;
import ru.hits.ai.application.service.calendar.CalendarSyncService;
import ru.hits.ai.domain.repository.CalendarSubscriptionRepository;

@Slf4j
@Component
@RequiredArgsConstructor
public class CalendarSyncScheduler {

    private final CalendarSubscriptionRepository subscriptions;
    private final CalendarSyncService syncService;

    @Async
    @Scheduled(fixedRateString = "${ai-helper.calendar.sync-interval}")
    public void refreshSchedules() {
        for (var team : NbaTeam.values()) {
            try {
                if (subscriptions.existsByTeam(team)) {
                    syncService.syncOnSchedule(team);
                }
            } catch (RuntimeException failure) {
                log.warn("Не удалось сохранить расписание NBA {}: {}", team, failure.getClass().getSimpleName());
            }
        }
    }
}
