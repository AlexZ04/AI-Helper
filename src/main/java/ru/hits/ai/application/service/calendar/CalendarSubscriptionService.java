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

@Service
@RequiredArgsConstructor
public class CalendarSubscriptionService {

    private final CalendarSubscriptionRepository subscriptions;
    private final CalendarScheduleRepository schedules;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void subscribe(SessionPlatform platform, String userId, NbaTeam team, ZoneId timezone) {
        schedules.findLockedByTeam(team).orElseThrow();
        CalendarSubscription subscription = subscriptions.findByPlatformAndPlatformUserIdAndTeam(platform, userId, team)
                .orElseGet(() -> new CalendarSubscription().setPlatform(platform).setPlatformUserId(userId)
                        .setTeam(team).setCreatedAt(Instant.now()));
        subscriptions.save(subscription.setTimezone(timezone.getId()));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean unsubscribe(SessionPlatform platform, String userId, NbaTeam team) {
        schedules.findLockedByTeam(team).orElseThrow();
        var subscription = subscriptions.findByPlatformAndPlatformUserIdAndTeam(platform, userId, team);
        subscription.ifPresent(subscriptions::delete);
        return subscription.isPresent();
    }

    public CalendarSchedule getSchedule(NbaTeam team) {
        return schedules.findById(team).orElseThrow();
    }
}
