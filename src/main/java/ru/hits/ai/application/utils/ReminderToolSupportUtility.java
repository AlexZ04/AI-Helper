package ru.hits.ai.application.utils;

import lombok.experimental.UtilityClass;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.scheduler.ReminderPatch;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.domain.entity.scheduler.ScheduledEvent;
import tools.jackson.databind.JsonNode;

import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@UtilityClass
public class ReminderToolSupportUtility {

    public boolean hasTelegramRecipient(ToolExecutionContext context) {
        return context.getPlatform() == SessionPlatform.TELEGRAM && context.getPlatformUserId() != null
                && context.getPlatformUserId().matches("[1-9][0-9]{0,15}");
    }

    public Map<String, Object> buildReminderFields() {
        return Map.of(
                "title", buildFieldSchema("string", "Необязательное название."),
                "schedule_type", buildFieldSchema("string", "ONCE, DAILY, WEEKLY или CRON. По умолчанию ONCE."),
                "content_type", buildFieldSchema("string", "TEXT, PROMPT или TEXT_AND_PROMPT. По умолчанию TEXT."),
                "scheduled_at", buildFieldSchema("string", "Дата и время для ONCE в формате ISO 8601 со смещением относительно UTC."),
                "local_time", buildFieldSchema("string", "Местное время для DAILY или WEEKLY в формате HH:mm."),
                "day_of_week", buildFieldSchema("string", "День недели для WEEKLY, от MONDAY до SUNDAY."),
                "cron_expression", buildFieldSchema("string", "Для CRON укажи выражение Spring из шести полей с 0 в поле секунд."),
                "timezone", buildFieldSchema("string", "Часовой пояс IANA для повторяющихся напоминаний, например Asia/Tomsk."),
                "text", buildFieldSchema("string", "Текст напоминания для TEXT или TEXT_AND_PROMPT."),
                "prompt", buildFieldSchema("string", "Инструкции по генерации текста для PROMPT или TEXT_AND_PROMPT."));
    }

    public Map<String, Object> buildObjectSchema(Map<String, Object> fields, String... required) {
        return Map.of("type", "object", "properties", fields, "required", List.of(required), "additionalProperties", false);
    }

    public Map<String, Object> buildFieldSchema(String type, String description) {
        return Map.of("type", type, "description", description);
    }

    public Map<String, Object> buildUpdateReminderFields() {
        Map<String, Object> result = new HashMap<>(buildReminderFields());
        result.put("id", buildFieldSchema("string", "UUID напоминания из результата reminder_list или ответа при создании."));
        return result;
    }

    public ReminderPatch parseReminderPatch(JsonNode args) {
        ReminderPatch patch = new ReminderPatch();
        patch.setTitle(readOptionalString(args, "title"));
        patch.setScheduleType(readOptionalString(args, "schedule_type"));
        patch.setContentType(readOptionalString(args, "content_type"));
        patch.setScheduledAt(readOptionalString(args, "scheduled_at"));
        patch.setLocalTime(readOptionalString(args, "local_time"));
        patch.setDayOfWeek(readOptionalString(args, "day_of_week"));
        patch.setCronExpression(readOptionalString(args, "cron_expression"));
        patch.setTimezone(readOptionalString(args, "timezone"));
        patch.setText(readOptionalString(args, "text"));
        patch.setPrompt(readOptionalString(args, "prompt"));
        return patch;
    }

    public UUID parseReminderId(JsonNode args) {
        String id = readOptionalString(args, "id");
        if (id == null || !id.matches("(?i)[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}")) {
            throw new IllegalArgumentException("Укажи UUID напоминания.");
        }
        return UUID.fromString(id);
    }

    public int parsePageNumber(JsonNode args) {
        JsonNode value = args.path("page");
        if (value.isMissingNode()) {
            return 0;
        }
        if (!value.isIntegralNumber() || !value.canConvertToInt()) {
            throw new IllegalArgumentException("Номер страницы должен быть целым числом.");
        }
        return value.intValue();
    }

    public String formatReminderSummary(ScheduledEvent event) {
        String label = event.getTitle();

        if (label == null) {
            label = event.getText().isBlank() ? event.getPrompt() : event.getText();
        }

        label = TextUtility.limitText(label, 160, "…");

        var time = event.getPlannedRunAt().atZone(ZoneId.of(event.getTimezone()));
        return "%s · %s · %s · %s · ID: %s".formatted(label.replaceAll("\\R", " "), event.getScheduleType(),
                time, event.isActive() ? "активно" : "неактивно", event.getId());
    }

    private String readOptionalString(JsonNode args, String name) {
        JsonNode value = args.path(name);
        if (value.isMissingNode()) {
            return null;
        }
        if (!value.isString()) {
            throw new IllegalArgumentException("Поле " + name + " должно быть строкой.");
        }
        return value.asString();
    }
}
