package ru.hits.ai.agent.tool.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.enums.NbaTeam;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.calendar.CalendarSubscriptionService;
import ru.hits.ai.application.service.calendar.CalendarSyncService;
import ru.hits.ai.application.utils.CalendarToolSupportUtility;
import tools.jackson.databind.JsonNode;

import java.time.ZoneId;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class CalendarSubscribeTool implements Tool {

    private static final int MAX_NOTIFY_MINUTES = 10_080;

    private final CalendarSubscriptionService subscriptions;
    private final CalendarSyncService syncService;

    @Override
    public String getName() {
        return "calendar_subscribe";
    }

    @Override
    public String getDescription() {
        return "Создаёт или обновляет подписку на календарь NBA. По явной просьбе включает уведомления перед матчами "
                + "через notify_minutes_before. Если интервал не задан пользователем, используй 1440 минут (сутки). "
                + "Чтобы выключить уведомления и оставить подписку, передай 0. Если поле не передано, настройка сохраняется. "
                + "Если часовой пояс не передан, используется сохранённый часовой пояс или часовой пояс приложения.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return CalendarToolSupportUtility.buildSchema(Map.of("team", CalendarToolSupportUtility.TEAM_FIELD,
                "timezone", CalendarToolSupportUtility.TIMEZONE_FIELD,
                "notify_minutes_before", Map.of("type", "integer", "minimum", 0, "maximum", MAX_NOTIFY_MINUTES,
                        "description", "За сколько минут до матча напомнить. 10 — за 10 минут, 1440 — за сутки, 0 — отключить уведомления.")), "team");
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        if (!CalendarToolSupportUtility.hasRecipient(context)) {
            return CalendarToolSupportUtility.RECIPIENT_REQUIRED;
        }

        NbaTeam team;
        ZoneId timezone;
        Integer notifyMinutesBefore;
        try {
            team = CalendarToolSupportUtility.readTeam(arguments);
            timezone = CalendarToolSupportUtility.readTimezone(arguments, false);
            notifyMinutesBefore = readNotifyMinutesBefore(arguments);
        } catch (IllegalArgumentException failure) {
            return failure.getMessage();
        }

        if (notifyMinutesBefore != null && notifyMinutesBefore > 0 && context.getPlatform() != SessionPlatform.TELEGRAM) {
            return "Уведомления о матчах доступны в Telegram.";
        }

        var subscription = subscriptions.subscribe(context.getPlatform(), context.getPlatformUserId(), team, timezone,
                notifyMinutesBefore);
        syncService.syncAfterSubscribe(team);
        var schedule = subscriptions.getSchedule(team);
        String message = "Подписка на %s сохранена. Часовой пояс %s.".formatted(team.getDisplayName(),
                subscription.getTimezone());

        if (subscription.getNotifyMinutesBefore() != null) {
            message += " Уведомления в Telegram включены. Интервал до матча — %d мин."
                    .formatted(subscription.getNotifyMinutesBefore());
        } else if (notifyMinutesBefore != null) {
            message += " Уведомления отключены.";
        }

        if (schedule.getLastSuccessfulSyncAt() == null) {
            return message + (schedule.getLastError() == null ? " Расписание ещё загружается."
                    : " Источник расписания недоступен. Агент повторит обновление автоматически.");
        }
        return message;
    }

    private Integer readNotifyMinutesBefore(JsonNode arguments) {
        JsonNode minutes = arguments.path("notify_minutes_before");
        if (minutes.isMissingNode()) {
            return null;
        }
        if (!minutes.isIntegralNumber() || !minutes.canConvertToInt() || minutes.intValue() < 0 || minutes.intValue() > MAX_NOTIFY_MINUTES) {
            throw new IllegalArgumentException("Укажите целое число от 1 до " + MAX_NOTIFY_MINUTES + " минут или 0 для отключения.");
        }
        return minutes.intValue();
    }
}
