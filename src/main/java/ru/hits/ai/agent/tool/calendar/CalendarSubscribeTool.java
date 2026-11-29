package ru.hits.ai.agent.tool.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.enums.NbaTeam;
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

    private final CalendarSubscriptionService subscriptions;
    private final CalendarSyncService syncService;

    @Override
    public String getName() {
        return "calendar_subscribe";
    }

    @Override
    public String getDescription() {
        return "Подписывает текущего пользователя на расписание команды NBA в режиме чтения или обновляет часовой пояс подписки. "
                + "Вызывай только по просьбе пользователя о подписке. Если часовой пояс неизвестен, уточни его.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return CalendarToolSupportUtility.buildSchema(Map.of("team", CalendarToolSupportUtility.TEAM_FIELD,
                "timezone", CalendarToolSupportUtility.TIMEZONE_FIELD), "team", "timezone");
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        if (!CalendarToolSupportUtility.hasRecipient(context)) {
            return CalendarToolSupportUtility.RECIPIENT_REQUIRED;
        }

        NbaTeam team;
        ZoneId timezone;
        try {
            team = CalendarToolSupportUtility.readTeam(arguments);
            timezone = CalendarToolSupportUtility.readTimezone(arguments, true);
        } catch (IllegalArgumentException failure) {
            return failure.getMessage();
        }

        subscriptions.subscribe(context.getPlatform(), context.getPlatformUserId(), team, timezone);
        syncService.syncAfterSubscribe(team);
        var schedule = subscriptions.getSchedule(team);
        String message = "Подписка на %s сохранена. Часовой пояс %s.".formatted(team.getDisplayName(), timezone);
        if (schedule.getLastSuccessfulSyncAt() == null) {
            return message + (schedule.getLastError() == null ? " Расписание ещё загружается."
                    : " Источник расписания недоступен. Агент повторит обновление автоматически.");
        }
        return message;
    }
}
