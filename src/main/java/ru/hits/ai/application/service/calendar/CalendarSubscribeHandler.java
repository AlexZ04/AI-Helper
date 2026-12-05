package ru.hits.ai.application.service.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.calendar.CalendarSubscriptionRequest;

/**
 * Обрабатывает запрос на подписку и связывает его с получателем уведомлений.
 */
@Service
@RequiredArgsConstructor
public class CalendarSubscribeHandler {

    private final CalendarSubscriptionService subscriptions;
    private final CalendarSyncService syncService;

    public String subscribe(SessionPlatform platform, String userId, CalendarSubscriptionRequest request) {
        var team = request.getTeam();
        var subscription = subscriptions.subscribe(platform, userId, team, request.getTimezone(),
                request.getNotifyMinutesBefore());
        syncService.syncAfterSubscribe(team);
        var schedule = subscriptions.getSchedule(team);
        String message = "Подписка на %s сохранена. Часовой пояс %s.".formatted(team.getDisplayName(),
                subscription.getTimezone());

        if (subscription.getNotifyMinutesBefore() != null) {
            message += " Уведомления в Telegram включены. Интервал до матча — %d мин."
                    .formatted(subscription.getNotifyMinutesBefore());
        } else if (request.getNotifyMinutesBefore() != null) {
            message += " Уведомления отключены.";
        }
        if (schedule.getLastSuccessfulSyncAt() == null) {
            return message + (schedule.getLastError() == null ? " Расписание ещё загружается."
                    : " Источник расписания недоступен. Агент повторит обновление автоматически.");
        }
        return message;
    }
}
