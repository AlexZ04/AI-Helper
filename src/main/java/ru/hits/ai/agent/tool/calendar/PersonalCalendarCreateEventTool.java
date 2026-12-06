package ru.hits.ai.agent.tool.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.calendar.PersonalCalendarService;
import ru.hits.ai.application.utils.CalendarToolSupportUtility;
import ru.hits.ai.client.calendar.PersonalCalendarException;
import tools.jackson.databind.JsonNode;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class PersonalCalendarCreateEventTool implements Tool {

    private final PersonalCalendarToolSupportService support;
    private final PersonalCalendarService calendar;

    @Override
    public String getName() {
        return "personal_calendar_create_event";
    }

    @Override
    public String getDescription() {
        return "Создаёт событие в личном Google Calendar только по явной просьбе текущего пользователя. "
                + "Уточни название, дату и время, если они неоднозначны; не придумывай длительность. "
                + "Для относительных дат сначала узнай текущее время через personal_calendar_status. "
                + "При all_day=true start/end — даты, end не включается. Участники и приглашения не добавляются. "
                + "Если уведомления нужны без указания срока, задай reminder_minutes=[10] и сообщи об этом пользователю. "
                + "Пустой массив отключает уведомления; без параметра действуют настройки календаря. "
                + "Не повторяй успешное создание без просьбы создать ещё одно событие.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return CalendarToolSupportUtility.buildSchema(Map.of(
                "title", Map.of("type", "string", "maxLength", 256),
                "start", Map.of("type", "string", "description", "ISO 8601 со смещением, например 2026-12-07T15:00:00+07:00; для all_day — YYYY-MM-DD."),
                "end", Map.of("type", "string", "description", "Конец события позже start; для all_day — следующий день после последнего дня события."),
                "timezone", CalendarToolSupportUtility.TIMEZONE_FIELD,
                "all_day", Map.of("type", "boolean", "default", false),
                "description", Map.of("type", "string", "maxLength", 4000),
                "location", Map.of("type", "string", "maxLength", 512),
                "reminder_minutes", Map.of("type", "array", "maxItems", 5,
                        "items", Map.of("type", "integer", "minimum", 0, "maximum", 40320),
                        "description", "Уведомления Google Calendar за указанное число минут до начала; [] отключает.")), "title", "start", "end");
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        var denied = support.checkAccess(context);
        if (denied.isPresent()) return denied.get();
        try {
            return calendar.create(support.event(arguments), context);
        } catch (IllegalArgumentException failure) {
            return failure.getMessage();
        } catch (PersonalCalendarException failure) {
            context.completeRequest(failure.getMessage());
            return failure.getMessage();
        }
    }
}
