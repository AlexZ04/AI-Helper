package ru.hits.ai.application.service.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.CalendarGameStatus;
import ru.hits.ai.application.enums.ScheduledExecutionStatus;
import ru.hits.ai.application.enums.NbaTeam;
import ru.hits.ai.domain.entity.calendar.CalendarEvent;
import ru.hits.ai.domain.entity.calendar.CalendarSubscription;
import ru.hits.ai.domain.entity.scheduler.ScheduledEvent;
import ru.hits.ai.domain.repository.CalendarEventRepository;
import ru.hits.ai.domain.repository.CalendarSubscriptionRepository;
import ru.hits.ai.domain.repository.ScheduledEventExecutionRepository;
import ru.hits.ai.domain.repository.ScheduledEventRepository;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Согласует напоминания о матчах с изменениями в расписании NBA.
 */
@Service
@RequiredArgsConstructor
public class CalendarReminderService {

    private static final Set<CalendarGameStatus> CONFIRMED_STATUSES =
            Set.of(CalendarGameStatus.SCHEDULED, CalendarGameStatus.RESCHEDULED);
    private static final DateTimeFormatter START_TIME = DateTimeFormatter.ofPattern("dd.MM.uuuu HH:mm xxx");

    private final CalendarSubscriptionRepository subscriptions;
    private final CalendarEventRepository calendarEvents;
    private final ScheduledEventRepository reminders;
    private final ScheduledEventExecutionRepository executions;

    public void refreshTeamReminders(NbaTeam team, Instant now) {
        var recipients = subscriptions.findByTeamAndNotifyMinutesBeforeIsNotNull(team);
        if (!recipients.isEmpty()) {
            var upcoming = upcomingMatches(team, now);
            recipients.forEach(subscription -> reconcileReminders(subscription, upcoming, now));
        }
    }

    public void refreshSubscriptionReminders(CalendarSubscription subscription, Instant now) {
        var upcoming = subscription.getNotifyMinutesBefore() == null
                ? List.<CalendarEvent>of() : upcomingMatches(subscription.getTeam(), now);
        reconcileReminders(subscription, upcoming, now);
    }

    public void cancelSubscriptionReminders(CalendarSubscription subscription, Instant now) {
        reconcileReminders(subscription, List.of(), now);
    }

    private List<CalendarEvent> upcomingMatches(NbaTeam team, Instant currentTime) {
        return calendarEvents.findByTeamAndStartsAtAfterAndStatusIn(team, currentTime, CONFIRMED_STATUSES);
    }

    private void reconcileReminders(CalendarSubscription subscription, List<CalendarEvent> upcoming, Instant now) {
        Map<UUID, ScheduledEvent> existing = reminders.findLockedByCalendarEvent_TeamAndPlatformAndPlatformUserId(
                        subscription.getTeam(), subscription.getPlatform(), subscription.getPlatformUserId())
                .stream().collect(Collectors.toMap(reminder -> reminder.getCalendarEvent().getId(), Function.identity()));

        for (CalendarEvent match : upcoming) {
            Instant notifyAt = match.getStartsAt().minus(subscription.getNotifyMinutesBefore(), ChronoUnit.MINUTES);
            String text = formatMatchReminder(subscription, match);
            ScheduledEvent reminder = existing.remove(match.getId());
            if (reminder == null) {
                reminders.save(new ScheduledEvent().setCalendarEvent(match).setPlatform(subscription.getPlatform())
                        .setPlatformUserId(subscription.getPlatformUserId()).setCreatedAt(now).setUpdatedAt(now)
                        .setPlannedRunAt(notifyAt).setNextRunAt(notifyAt).setText(text).setActive(true));
            } else {
                refreshReminder(reminder, notifyAt, text, now);
            }
        }

        existing.values().stream().filter(ScheduledEvent::isActive)
                .forEach(reminder -> reminder.setActive(false).setUpdatedAt(now));
    }

    private void refreshReminder(ScheduledEvent reminder, Instant notifyAt, String text, Instant now) {
        boolean changedTime = !notifyAt.equals(reminder.getPlannedRunAt());
        if (!reminder.isActive()) {
            if (executions.existsByEventIdAndStatus(reminder.getId(), ScheduledExecutionStatus.SUCCESS)
                    || (!changedTime && executions.findByEventIdAndScheduledAt(reminder.getId(), notifyAt).isPresent())) {
                return;
            }
        }
        if (changedTime || !reminder.isActive()) {
            reminder.setPlannedRunAt(notifyAt).setNextRunAt(notifyAt).setActive(true);
        }
        reminder.setText(text).setUpdatedAt(now);
    }

    private String formatMatchReminder(CalendarSubscription subscription, CalendarEvent match) {
        String opponent = match.getOpponent() == null ? "соперник пока неизвестен" : match.getOpponent();
        var start = match.getStartsAt().atZone(ZoneId.of(subscription.getTimezone()));
        return "🏀 Матч NBA · %s — %s\nНачало %s (%s)".formatted(
                match.getTeam().getDisplayName(), opponent, START_TIME.format(start), subscription.getTimezone());
    }
}
