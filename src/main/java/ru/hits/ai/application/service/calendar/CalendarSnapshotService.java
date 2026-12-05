package ru.hits.ai.application.service.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.hits.ai.application.enums.CalendarGameStatus;
import ru.hits.ai.application.enums.NbaTeam;
import ru.hits.ai.application.models.calendar.NbaCalendarGame;
import ru.hits.ai.application.models.calendar.NbaCalendarSnapshot;
import ru.hits.ai.domain.entity.calendar.CalendarEvent;
import ru.hits.ai.domain.entity.calendar.CalendarSchedule;
import ru.hits.ai.domain.repository.CalendarEventRepository;
import ru.hits.ai.domain.repository.CalendarScheduleRepository;
import ru.hits.ai.infrastructure.calendar.NbaIcsParser;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Сохраняет импортированное расписание и результаты его синхронизации.
 */
@Service
@RequiredArgsConstructor
public class CalendarSnapshotService {

    private final CalendarScheduleRepository schedules;
    private final CalendarEventRepository events;
    private final CalendarReminderService reminders;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean claimSync(NbaTeam team, Instant attempt, Duration minInterval) {
        CalendarSchedule schedule = lockSchedule(team);
        if (schedule.getLastAttemptAt() != null && schedule.getLastAttemptAt().plus(minInterval).isAfter(attempt)) {
            return false;
        }
        schedule.setLastAttemptAt(attempt);
        return true;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveSnapshot(NbaTeam team, Instant attempt, NbaCalendarSnapshot snapshot, Instant syncedAt) {
        CalendarSchedule schedule = lockSchedule(team);
        if (!attempt.equals(schedule.getLastAttemptAt())) {
            return;
        }

        Map<String, CalendarEvent> existing = new HashMap<>();
        events.findByTeam(team).forEach(event -> existing.put(event.getExternalId(), event));
        var created = new ArrayList<CalendarEvent>();
        for (NbaCalendarGame game : snapshot.getGames().values()) {
            CalendarEvent event = existing.remove(game.getExternalId());
            if (event == null) {
                event = new CalendarEvent().setTeam(team).setExternalId(game.getExternalId());
                created.add(event);
            }
            applyEvent(event, game);
        }
        events.saveAll(created);

        if (snapshot.isComplete()) {
            LocalDate today = syncedAt.atZone(NbaIcsParser.SOURCE_TIMEZONE).toLocalDate();
            existing.values().stream().filter(event -> isFutureOrUndated(event, syncedAt, today))
                    .filter(event -> event.getStatus() != CalendarGameStatus.CANCELLED)
                    .filter(event -> event.getStatus() != CalendarGameStatus.POSTPONED)
                    .forEach(event -> event.setStatus(CalendarGameStatus.REMOVED));
        }
        schedule.setLastSuccessfulSyncAt(syncedAt).setLastError(null);
        reminders.refreshTeamReminders(team, syncedAt);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailure(NbaTeam team, Instant attempt, String message) {
        CalendarSchedule schedule = lockSchedule(team);
        if (attempt.equals(schedule.getLastAttemptAt())) {
            schedule.setLastError(message);
        }
    }

    private CalendarSchedule lockSchedule(NbaTeam team) {
        return schedules.findLockedByTeam(team).orElseThrow();
    }

    private void applyEvent(CalendarEvent event, NbaCalendarGame game) {
        CalendarGameStatus status = game.getStatus();
        boolean hasNewDate = game.getStartsAt() != null || game.getMatchDate() != null;
        boolean hadDate = event.getStartsAt() != null || event.getMatchDate() != null;
        boolean dateChanged = hasNewDate && hadDate && (!Objects.equals(event.getStartsAt(), game.getStartsAt())
                || !Objects.equals(event.getMatchDate(), game.getMatchDate()));

        if (status == CalendarGameStatus.SCHEDULED && (dateChanged || event.getStatus() == CalendarGameStatus.RESCHEDULED)) {
            status = CalendarGameStatus.RESCHEDULED;
        }
        if (hasNewDate) {
            event.setStartsAt(game.getStartsAt()).setMatchDate(game.getMatchDate());
        }
        if (game.getOpponent() != null) {
            event.setOpponent(game.getOpponent());
        }
        event.setStatus(status);
    }

    private boolean isFutureOrUndated(CalendarEvent event, Instant now, LocalDate today) {
        if (event.getStartsAt() != null) {
            return !event.getStartsAt().isBefore(now);
        }
        return event.getMatchDate() == null || !event.getMatchDate().isBefore(today);
    }
}
