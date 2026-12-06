package ru.hits.ai.application.service.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.models.calendar.GoogleCalendarEvent;
import ru.hits.ai.application.models.calendar.PersonalCalendarQuery;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.client.calendar.GoogleCalendarClient;
import ru.hits.ai.client.calendar.PersonalCalendarException;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PersonalCalendarService {

    private final PersonalCalendarSettings settings;
    private final GoogleCalendarClient client;
    private final ObjectMapper objectMapper;
    private final PersonalCalendarIdentityService identities;
    private final PersonalCalendarTokenService tokens;

    public String status(ToolExecutionContext context) {
        String subject = identities.subject(context);
        var now = ZonedDateTime.now(ZoneId.of(settings.getTimezone()));
        boolean connected = tokens.isConnected(subject);
        if (connected) client.list(subject, now.toInstant(), now.plusSeconds(1).toInstant(), now.getZone(), 1, null);
        return objectMapper.writeValueAsString(Map.of("connected", connected, "calendar", settings.getCalendarId(),
                "timezone", settings.getTimezone(), "current_time", now.toOffsetDateTime().toString(),
                "setup", "/calendar_connect"));
    }

    public String events(PersonalCalendarQuery query, ToolExecutionContext context) {
        return objectMapper.writeValueAsString(Map.of("from", query.getFrom().toString(), "until", query.getUntil().toString(),
                "timezone", query.getTimezone().getId(), "calendar_response", client.list(identities.subject(context), query.getFrom(), query.getUntil(), query.getTimezone(),
                        query.getLimit(), query.getPageToken())));
    }

    public String create(GoogleCalendarEvent event, ToolExecutionContext context) {
        UUID fingerprint = UUID.nameUUIDFromBytes(objectMapper.writeValueAsString(event).getBytes(StandardCharsets.UTF_8));
        event.setId(context.getOrCreateCalendarEventId(fingerprint));
        GoogleCalendarEvent result = client.create(identities.subject(context), event);
        if (!event.getId().equals(result.getId()) || result.getStart() == null || result.getEnd() == null) {
            throw new PersonalCalendarException("Не удалось подтвердить создание события. Проверь список событий перед повторной попыткой.");
        }
        if ("cancelled".equals(result.getStatus())) {
            throw new PersonalCalendarException("Событие с этим кодом уже отменено. Проверь календарь перед повторным созданием.");
        }
        return objectMapper.writeValueAsString(Map.of("status", "event_available", "event", result));
    }
}
