package ru.hits.ai.agent.tool.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.enums.NbaTeam;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.calendar.CalendarSubscriptionService;
import ru.hits.ai.application.utils.CalendarToolSupportUtility;
import tools.jackson.databind.JsonNode;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class CalendarUnsubscribeTool implements Tool {

    private final CalendarSubscriptionService subscriptions;

    @Override
    public String getName() {
        return "calendar_unsubscribe";
    }

    @Override
    public String getDescription() {
        return "Remove the current user's subscription to an NBA team's schedule when the user asks to unsubscribe.";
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
        return subscriptions.unsubscribe(context.getPlatform(), context.getPlatformUserId(), team)
                ? "Подписка на " + team.getDisplayName() + " удалена."
                : "У вас нет подписки на " + team.getDisplayName() + ".";
    }
}
