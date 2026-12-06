package ru.hits.ai.client.calendar;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import ru.hits.ai.application.models.calendar.GoogleCalendarEvent;
import ru.hits.ai.application.models.calendar.GoogleCalendarEventsResponse;
import ru.hits.ai.application.service.calendar.PersonalCalendarSettings;
import ru.hits.ai.application.service.calendar.PersonalCalendarTokenService;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.function.Function;

@Component
@RequiredArgsConstructor
public class GoogleCalendarClient {

    private final PersonalCalendarSettings settings;
    private final PersonalCalendarTokenService tokens;

    private RestClient calendarClient;

    @PostConstruct
    void initialize() {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(15));
        calendarClient = RestClient.builder().baseUrl("https://www.googleapis.com/calendar/v3")
                .requestFactory(factory).build();
    }

    public GoogleCalendarEventsResponse list(String subject, Instant from, Instant until, ZoneId timezone, int limit, String pageToken) {
        return execute(subject, token -> calendarClient.get().uri(builder -> {
                    builder.path("/calendars/{calendar}/events")
                            .queryParam("timeMin", from.toString()).queryParam("timeMax", until.toString())
                            .queryParam("timeZone", timezone.getId()).queryParam("singleEvents", true)
                            .queryParam("orderBy", "startTime").queryParam("maxResults", limit)
                            .queryParam("showDeleted", false);
                    if (pageToken != null) builder.queryParam("pageToken", pageToken);
                    return builder.build(settings.getCalendarId());
                }).headers(headers -> headers.setBearerAuth(token)).retrieve().body(GoogleCalendarEventsResponse.class));
    }

    public GoogleCalendarEvent create(String subject, GoogleCalendarEvent event) {
        try {
            return execute(subject, token -> {
                try {
                    return calendarClient.post().uri(builder -> builder.path("/calendars/{calendar}/events")
                                    .queryParam("sendUpdates", "none").build(settings.getCalendarId()))
                            .headers(headers -> headers.setBearerAuth(token)).contentType(MediaType.APPLICATION_JSON)
                            .body(event).retrieve().body(GoogleCalendarEvent.class);
                } catch (RestClientResponseException failure) {
                    if (failure.getStatusCode().value() != 409) throw failure;
                    return calendarClient.get().uri("/calendars/{calendar}/events/{event}", settings.getCalendarId(), event.getId())
                            .headers(headers -> headers.setBearerAuth(token)).retrieve().body(GoogleCalendarEvent.class);
                }
            });
        } catch (PersonalCalendarException failure) {
            if (!failure.isResultUnknown()) throw failure;
            throw new PersonalCalendarException(failure.getMessage()
                    + " Перед повторным созданием проверь список событий: предыдущий запрос мог выполниться.", true);
        }
    }

    public void verifyAccess(String token) {
        try {
            calendarClient.get().uri(builder -> builder.path("/calendars/{calendar}/events")
                            .queryParam("maxResults", 1).build(settings.getCalendarId()))
                    .headers(headers -> headers.setBearerAuth(token)).retrieve().toBodilessEntity();
        } catch (RestClientException failure) {
            throw new PersonalCalendarException("Не удалось проверить Calendar API. Проверь включение Google Calendar API и выданные права.");
        }
    }

    private <T> T execute(String subject, Function<String, T> operation) {
        if (!settings.isConfigured()) {
            throw new PersonalCalendarException("Администратор ещё не настроил OAuth Google Calendar.");
        }
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                T result = operation.apply(tokens.accessToken(subject));
                if (result == null) throw new PersonalCalendarException("Google Calendar вернул пустой ответ.", true);
                return result;
            } catch (RestClientResponseException failure) {
                int status = failure.getStatusCode().value();
                if (status == 401 && attempt == 0) {
                    tokens.invalidate(subject);
                    continue;
                }
                throw new PersonalCalendarException(switch (status) {
                    case 400 -> "Google Calendar отклонил параметры запроса (HTTP 400). Проверь формат времени, часовой пояс и уведомления. Запрос не выполнен.";
                    case 401 -> "Доступ к Google Calendar отозван. Выполни /calendar_connect.";
                    case 403 -> "Google Calendar отклонил доступ. Проверь включение Calendar API и права аккаунта.";
                    case 404 -> "Личный календарь не найден. Проверь calendar-id в настройках.";
                    case 429 -> "Превышен лимит Google Calendar. Повтори запрос позже.";
                    default -> "Google Calendar вернул HTTP " + status + ".";
                }, status >= 500);
            } catch (RestClientException | HttpMessageConversionException failure) {
                throw new PersonalCalendarException("Не удалось подтвердить результат запроса к Google Calendar.", true);
            }
        }
        throw new PersonalCalendarException("Не удалось авторизоваться в Google Calendar.");
    }

}
