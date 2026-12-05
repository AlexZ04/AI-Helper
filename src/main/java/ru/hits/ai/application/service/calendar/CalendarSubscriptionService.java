package ru.hits.ai.application.service.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.hits.ai.application.enums.NbaTeam;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.domain.entity.calendar.CalendarSchedule;
import ru.hits.ai.domain.entity.calendar.CalendarSubscription;
import ru.hits.ai.domain.repository.CalendarScheduleRepository;
import ru.hits.ai.domain.repository.CalendarSubscriptionRepository;

import java.time.Instant;
import java.time.ZoneId;

/**
 * Управляет подписками пользователей на расписание команд NBA.
 */
@Service
@RequiredArgsConstructor
public class CalendarSubscriptionService {

    private final CalendarSubscriptionRepository subscriptions;
    private final CalendarScheduleRepository schedules;
    private final CalendarReminderService reminders;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public CalendarSubscription subscribe(SessionPlatform platform, String userId, NbaTeam team, ZoneId timezone,
                                          Integer notifyMinutesBefore) {
        schedules.findLockedByTeam(team).orElseThrow();
        CalendarSubscription subscription = subscriptions.findByPlatformAndPlatformUserIdAndTeam(platform, userId, team)
                .orElseGet(() -> new CalendarSubscription().setPlatform(platform).setPlatformUserId(userId)
                        .setTeam(team).setCreatedAt(Instant.now()).setTimezone(ZoneId.systemDefault().getId()));

        if (timezone != null) {
            subscription.setTimezone(timezone.getId());
        }
        if (notifyMinutesBefore != null) {
            subscription.setNotifyMinutesBefore(notifyMinutesBefore == 0 ? null : notifyMinutesBefore);
        }

        CalendarSubscription saved = subscriptions.save(subscription);
        if (notifyMinutesBefore != null || saved.getNotifyMinutesBefore() != null) {
            reminders.refreshSubscriptionReminders(saved, Instant.now());
        }
        return saved;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean unsubscribe(SessionPlatform platform, String userId, NbaTeam team) {
        schedules.findLockedByTeam(team).orElseThrow();
        var subscription = subscriptions.findByPlatformAndPlatformUserIdAndTeam(platform, userId, team);
        subscription.ifPresent(value -> {
            reminders.cancelSubscriptionReminders(value, Instant.now());
            subscriptions.delete(value);
        });
        return subscription.isPresent();
    }

    public boolean hasSubscription(SessionPlatform platform, String userId, NbaTeam team) {
        return subscriptions.findByPlatformAndPlatformUserIdAndTeam(platform, userId, team).isPresent();
    }

    public CalendarSchedule getSchedule(NbaTeam team) {
        return schedules.findById(team).orElseThrow();
    }
}
