package ru.hits.ai.application.utils;

import lombok.experimental.UtilityClass;
import org.springframework.util.StringUtils;
import ru.hits.ai.application.enums.NbaTeam;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import tools.jackson.databind.JsonNode;

import java.time.ZoneId;
import java.util.List;
import java.util.Map;

@UtilityClass
public class CalendarToolSupportUtility {

    public final String RECIPIENT_REQUIRED = "У календаря должна быть учётная запись пользователя.";
    public final Map<String, String> TEAM_FIELD = Map.of("type", "string",
            "description", "Код команды NBA или её название на английском, например LAL, Boston Celtics или Dallas Mavericks.");
    public final Map<String, String> TIMEZONE_FIELD = Map.of("type", "string",
            "description", "Часовой пояс пользователя в формате IANA, например Asia/Tomsk или America/New_York.");

    public boolean hasRecipient(ToolExecutionContext context) {
        return context.getPlatform() != null && StringUtils.hasText(context.getPlatformUserId());
    }

    public Map<String, Object> buildSchema(Map<String, Object> fields, String... required) {
        return Map.of("type", "object", "properties", fields, "required", List.of(required), "additionalProperties", false);
    }

    public NbaTeam readTeam(JsonNode arguments) {
        JsonNode team = arguments.path("team");
        if (!team.isString() || team.asString().isBlank()) {
            throw new IllegalArgumentException("Укажите команду NBA.");
        }
        return NbaTeam.compareInput(team.asString());
    }

    public ZoneId readTimezone(JsonNode arguments, boolean required) {
        JsonNode timezone = arguments.path("timezone");
        if (!required && timezone.isMissingNode()) {
            return null;
        }
        if (!timezone.isString() || !ZoneId.getAvailableZoneIds().contains(timezone.asString())) {
            throw new IllegalArgumentException("Укажите часовой пояс IANA, например Asia/Tomsk.");
        }
        return ZoneId.of(timezone.asString());
    }

    public int readLimit(JsonNode arguments) {
        JsonNode limit = arguments.path("limit");
        if (limit.isMissingNode()) {
            return 5;
        }
        if (!limit.isIntegralNumber() || !limit.canConvertToInt() || limit.intValue() < 1 || limit.intValue() > 20) {
            throw new IllegalArgumentException("Запросите от 1 до 20 матчей.");
        }
        return limit.intValue();
    }
}
