package ru.hits.ai.agent.tool.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.calendar.CalendarEventsService;
import ru.hits.ai.application.utils.CalendarToolSupportUtility;
import tools.jackson.databind.JsonNode;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class CalendarEventsTool implements Tool {

    private final CalendarEventsService events;

    @Override
    public String getName() {
        return "calendar_events";
    }

    @Override
    public String getDescription() {
        return "Показывает ближайшие матчи команды NBA, на которую подписан текущий пользователь, с соперниками, местными датами, "
                + "временем и статусами матчей. Использует часовой пояс подписки, если пользователь не попросил указать другой.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return CalendarToolSupportUtility.buildSchema(Map.of("team", CalendarToolSupportUtility.TEAM_FIELD,
                "timezone", CalendarToolSupportUtility.TIMEZONE_FIELD,
                "limit", Map.of("type", "integer", "minimum", 1, "maximum", 20, "default", 5)), "team");
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        if (!CalendarToolSupportUtility.hasRecipient(context)) {
            return CalendarToolSupportUtility.RECIPIENT_REQUIRED;
        }
        try {
            var team = CalendarToolSupportUtility.readTeam(arguments);
            var timezone = CalendarToolSupportUtility.readTimezone(arguments, false);
            int limit = CalendarToolSupportUtility.readLimit(arguments);
            return events.renderUpcoming(context.getPlatform(), context.getPlatformUserId(), team, timezone, limit);
        } catch (IllegalArgumentException failure) {
            return failure.getMessage();
        }
    }
}
