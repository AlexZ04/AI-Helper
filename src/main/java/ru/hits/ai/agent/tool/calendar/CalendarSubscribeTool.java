package ru.hits.ai.agent.tool.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.enums.NbaTeam;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.calendar.CalendarSubscriptionRequest;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.calendar.CalendarSubscribeHandler;
import ru.hits.ai.application.service.scheduler.ReminderRecipientService;
import ru.hits.ai.application.utils.CalendarToolSupportUtility;
import tools.jackson.databind.JsonNode;

import java.time.ZoneId;
import java.util.Map;

/**
 * Подписывает пользователя на расписание команды NBA и настраивает уведомления при запросе.
 */
@Component
@RequiredArgsConstructor
public class CalendarSubscribeTool implements Tool {

    private static final int MAX_NOTIFY_MINUTES = 10_080;

    private final CalendarSubscribeHandler subscriptions;
    private final ReminderRecipientService recipients;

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

        var request = new CalendarSubscriptionRequest(team, timezone, notifyMinutesBefore);
        if (context.getPlatform() == SessionPlatform.CLI) {
            var telegramId = recipients.findOwnerTelegramUserId();
            if (telegramId.isPresent()) {
                return subscriptions.subscribe(SessionPlatform.TELEGRAM, telegramId.get(), request);
            }
            if (notifyMinutesBefore != null && notifyMinutesBefore > 0) {
                String message = "Для уведомлений о матчах нужно подтвердить Telegram в терминале.";
                context.setPendingCalendarSubscription(request);
                context.completeRequest(message);
                return message;
            }
        }
        return subscriptions.subscribe(context.getPlatform(), context.getPlatformUserId(), request);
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
