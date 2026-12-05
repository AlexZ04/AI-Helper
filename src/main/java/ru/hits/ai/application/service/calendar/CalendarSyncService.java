package ru.hits.ai.application.service.calendar;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.NbaTeam;
import ru.hits.ai.client.calendar.NbaCalendarSourceClient;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Загружает и синхронизирует расписание NBA из внешнего источника.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CalendarSyncService {

    private static final Duration CONCURRENT_SYNC_INTERVAL = Duration.ofMinutes(2);
    private static final String SOURCE_ERROR = "Источник расписания временно недоступен или прислал некорректный календарь.";

    private final NbaCalendarSourceClient source;
    private final CalendarSnapshotService snapshots;

    @Value("${ai-helper.calendar.sync-interval}")
    private Duration syncInterval;

    public void syncAfterSubscribe(NbaTeam team) {
        sync(team, syncInterval);
    }

    public void syncOnSchedule(NbaTeam team) {
        sync(team, CONCURRENT_SYNC_INTERVAL);
    }

    private void sync(NbaTeam team, Duration minInterval) {
        Instant attempt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (!snapshots.claimSync(team, attempt, minInterval)) {
            return;
        }

        try {
            var snapshot = source.fetch(team);
            snapshots.saveSnapshot(team, attempt, snapshot, Instant.now());
        } catch (IOException failure) {
            snapshots.markFailure(team, attempt, SOURCE_ERROR);
            log.warn("Не удалось обновить календарь NBA {}: {}", team, failure.getMessage());
        }
    }
}
