package ru.hits.ai.agent.tool.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.enums.NbaTeam;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.calendar.CalendarSubscriptionService;
import ru.hits.ai.application.service.scheduler.ReminderRecipientService;
import ru.hits.ai.application.utils.CalendarToolSupportUtility;
import tools.jackson.databind.JsonNode;

import java.util.Map;

/**
 * Отключает подписку пользователя на календарь выбранной команды NBA.
 */
@Component
@RequiredArgsConstructor
public class CalendarUnsubscribeTool implements Tool {

    private final CalendarSubscriptionService subscriptions;
    private final ReminderRecipientService recipients;

    @Override
    public String getName() {
        return "calendar_unsubscribe";
    }

    @Override
    public String getDescription() {
        return "Удаляет подписку текущего пользователя на расписание команды NBA по его просьбе.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return CalendarToolSupportUtility.buildSchema(Map.of("team", CalendarToolSupportUtility.TEAM_FIELD), "team");
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        if (!CalendarToolSupportUtility.hasRecipient(context)) {
            return CalendarToolSupportUtility.RECIPIENT_REQUIRED;
        }

        NbaTeam team;
        try {
            team = CalendarToolSupportUtility.readTeam(arguments);
        } catch (IllegalArgumentException failure) {
            return failure.getMessage();
        }
        boolean removedFromTelegram = context.getPlatform() == SessionPlatform.CLI
                && recipients.findOwnerTelegramUserId()
                .map(id -> subscriptions.unsubscribe(SessionPlatform.TELEGRAM, id, team))
                .orElse(false);
        return (removedFromTelegram || subscriptions.unsubscribe(context.getPlatform(), context.getPlatformUserId(), team))
                ? "Подписка на " + team.getDisplayName() + " удалена."
                : "У вас нет подписки на " + team.getDisplayName() + ".";
    }
}
