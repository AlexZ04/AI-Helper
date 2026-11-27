package ru.hits.ai.agent.tool;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.scheduler.ReminderService;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class ReminderCreateTool implements Tool {

    private static final int MAX_TEXT_LENGTH = 4096;

    private final ReminderService reminderService;

    @Override
    public String getName() {
        return "reminder_create";
    }

    @Override
    public String getDescription() {
        return "Schedule one plain-text Telegram reminder for the current user at a future date and time. "
                + "Use only when the user explicitly asks for a reminder. Resolve relative dates using get_current_time.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of(
                        "scheduled_at", Map.of("type", "string", "format", "date-time",
                                "description", "ISO 8601 time with an explicit UTC offset, e.g. 2026-12-01T15:00:00+07:00."),
                        "text", Map.of("type", "string", "minLength", 1, "maxLength", MAX_TEXT_LENGTH,
                                "description", "Plain text to send once at the specified time.")),
                "required", List.of("scheduled_at", "text"), "additionalProperties", false);
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        if (context.getPlatform() != SessionPlatform.TELEGRAM || context.getPlatformUserId() == null
                || !context.getPlatformUserId().matches("[1-9][0-9]{0,15}")) {
            return "Напоминание доступно только из чата Telegram.";
        }

        JsonNode text = arguments.path("text");
        if (!text.isString() || text.asString().isBlank() || text.asString().length() > MAX_TEXT_LENGTH
                || text.asString().indexOf(0) >= 0) {
            return "Укажи непустой текст напоминания длиной до 4096 символов.";
        }

        OffsetDateTime scheduledAt;
        try {
            JsonNode time = arguments.path("scheduled_at");
            if (!time.isString() || time.asString().length() > 35) {
                return "Укажи время напоминания в ISO 8601 с часовым смещением.";
            }
            scheduledAt = OffsetDateTime.parse(time.asString());
        } catch (DateTimeParseException failure) {
            return "Укажи время напоминания в ISO 8601 с часовым смещением.";
        }

        if (!scheduledAt.toInstant().isAfter(Instant.now()) || scheduledAt.getYear() > 9999) {
            return "Укажи дату и время напоминания в будущем.";
        }

        var reminder = reminderService.scheduleForTelegram(context.getPlatformUserId(), scheduledAt.toInstant(), text.asString().strip());
        return "Напоминание запланировано на " + scheduledAt + ". ID: " + reminder.getId();
    }
}
