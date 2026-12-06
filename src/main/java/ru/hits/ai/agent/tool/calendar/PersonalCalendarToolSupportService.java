package ru.hits.ai.agent.tool.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.application.models.calendar.GoogleCalendarEvent;
import ru.hits.ai.application.models.calendar.PersonalCalendarQuery;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.calendar.PersonalCalendarSettings;
import ru.hits.ai.application.service.calendar.PersonalCalendarIdentityService;
import ru.hits.ai.client.calendar.PersonalCalendarException;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class PersonalCalendarToolSupportService {

    private final PersonalCalendarSettings settings;
    private final PersonalCalendarIdentityService identities;

    public Optional<String> checkAccess(ToolExecutionContext context) {
        try {
            identities.subject(context);
            context.markPrivateTurn();
            return Optional.empty();
        } catch (PersonalCalendarException failure) {
            return Optional.of(failure.getMessage());
        }
    }

    public ZoneId timezone(JsonNode arguments) {
        String value = text(arguments, "timezone", false, 100);
        try {
            return ZoneId.of(value == null ? settings.getTimezone() : value);
        } catch (java.time.DateTimeException failure) {
            throw new IllegalArgumentException("Укажи часовой пояс IANA, например Asia/Krasnoyarsk.");
        }
    }

    public PersonalCalendarQuery query(JsonNode arguments) {
        ZoneId zone = timezone(arguments);
        String period = text(arguments, "period", false, 30);
        period = period == null ? "next_7_days" : period;
        ZonedDateTime now = ZonedDateTime.now(zone);
        Instant from;
        Instant until;
        switch (period) {
            case "today" -> {
                from = now.toLocalDate().atStartOfDay(zone).toInstant();
                until = now.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant();
            }
            case "tomorrow" -> {
                from = now.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant();
                until = now.toLocalDate().plusDays(2).atStartOfDay(zone).toInstant();
            }
            case "next_7_days" -> {
                from = now.toInstant();
                until = now.plusDays(7).toInstant();
            }
            case "custom" -> {
                from = boundary(text(arguments, "from", true, 100), zone);
                until = boundary(text(arguments, "until", true, 100), zone);
            }
            default -> throw new IllegalArgumentException("Выбери period: today, tomorrow, next_7_days или custom.");
        }
        if (!"custom".equals(period) && (arguments.has("from") || arguments.has("until"))) {
            throw new IllegalArgumentException("Для from и until укажи period=custom.");
        }
        if (!until.isAfter(from) || Duration.between(from, until).compareTo(Duration.ofDays(90)) > 0) {
            throw new IllegalArgumentException("Интервал должен быть положительным и не больше 90 дней; until не включается.");
        }
        JsonNode limit = arguments.path("limit");
        int count = limit.isMissingNode() ? 10 : limit.isIntegralNumber() && limit.canConvertToInt() ? limit.intValue() : -1;
        if (count < 1 || count > 50) throw new IllegalArgumentException("Лимит событий должен быть от 1 до 50.");
        return new PersonalCalendarQuery(from, until, zone, count, text(arguments, "page_token", false, 4096));
    }

    public GoogleCalendarEvent event(JsonNode arguments) {
        ZoneId zone = timezone(arguments);
        var result = new GoogleCalendarEvent();
        result.setSummary(text(arguments, "title", true, 256));
        result.setDescription(text(arguments, "description", false, 4000));
        result.setLocation(text(arguments, "location", false, 512));
        JsonNode reminders = arguments.path("reminder_minutes");
        if (!reminders.isMissingNode()) {
            if (!reminders.isArray() || reminders.size() > 5) {
                throw new IllegalArgumentException("reminder_minutes — массив до 5 значений; пустой массив отключает уведомления.");
            }
            var overrides = new ArrayList<GoogleCalendarEvent.Reminder>();
            for (JsonNode reminder : reminders) {
                if (!reminder.isIntegralNumber() || !reminder.canConvertToInt() || reminder.intValue() < 0 || reminder.intValue() > 40320) {
                    throw new IllegalArgumentException("Уведомление задаётся целым числом минут до события от 0 до 40320.");
                }
                overrides.add(new GoogleCalendarEvent.Reminder("popup", reminder.intValue()));
            }
            result.setReminders(new GoogleCalendarEvent.Reminders(false, overrides));
        }
        JsonNode allDay = arguments.path("all_day");
        if (!allDay.isMissingNode() && !allDay.isBoolean()) throw new IllegalArgumentException("all_day должен быть true или false.");
        String start = text(arguments, "start", true, 100);
        String end = text(arguments, "end", true, 100);
        try {
            if (allDay.asBoolean(false)) {
                LocalDate first = LocalDate.parse(start);
                LocalDate last = LocalDate.parse(end);
                if (!last.isAfter(first) || ChronoUnit.DAYS.between(first, last) > 366) throw new IllegalArgumentException();
                result.setStart(new GoogleCalendarEvent.EventTime(null, first.toString(), null));
                result.setEnd(new GoogleCalendarEvent.EventTime(null, last.toString(), null));
            } else {
                Instant first = OffsetDateTime.parse(start).toInstant();
                Instant last = OffsetDateTime.parse(end).toInstant();
                if (!last.isAfter(first) || Duration.between(first, last).compareTo(Duration.ofDays(366)) > 0) throw new IllegalArgumentException();
                result.setStart(new GoogleCalendarEvent.EventTime(DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(first.atZone(zone)), null, zone.getId()));
                result.setEnd(new GoogleCalendarEvent.EventTime(DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(last.atZone(zone)), null, zone.getId()));
            }
        } catch (java.time.DateTimeException | IllegalArgumentException failure) {
            throw new IllegalArgumentException("Укажи start и end с часовым смещением ISO 8601, например 2026-12-07T15:00:00+07:00. "
                    + "Для all_day=true нужны даты YYYY-MM-DD, end — следующий день после последнего дня события. Длительность не больше 366 дней, end позже start.");
        }
        return result;
    }

    private Instant boundary(String value, ZoneId zone) {
        try {
            return value.contains("T") ? OffsetDateTime.parse(value).toInstant() : LocalDate.parse(value).atStartOfDay(zone).toInstant();
        } catch (java.time.DateTimeException failure) {
            throw new IllegalArgumentException("Границы интервала должны быть датами YYYY-MM-DD или ISO 8601 с часовым смещением.");
        }
    }

    private String text(JsonNode arguments, String name, boolean required, int maxLength) {
        JsonNode value = arguments.path(name);
        if (value.isMissingNode() && !required) return null;
        if (!value.isString() || value.asString().isBlank() || value.asString().length() > maxLength
                || value.asString().indexOf(0) >= 0) throw new IllegalArgumentException("Некорректное поле " + name + ".");
        return value.asString().strip();
    }
}
