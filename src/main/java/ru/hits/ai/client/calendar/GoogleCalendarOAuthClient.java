package ru.hits.ai.client.calendar;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import ru.hits.ai.application.models.calendar.GoogleCalendarTokenResponse;
import ru.hits.ai.application.service.calendar.PersonalCalendarSettings;

import java.net.http.HttpClient;
import java.time.Duration;

@Component
@RequiredArgsConstructor
public class GoogleCalendarOAuthClient {

    public static final String SCOPE = "https://www.googleapis.com/auth/calendar.events.owned";
    private final PersonalCalendarSettings settings;
    private RestClient client;

    @PostConstruct
    void initialize() {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(15));
        client = RestClient.builder().baseUrl("https://oauth2.googleapis.com").requestFactory(factory).build();
    }

    public GoogleCalendarTokenResponse exchange(String code, String verifier, String redirectUri) {
        var form = credentials();
        form.add("grant_type", "authorization_code");
        form.add("code", code);
        form.add("code_verifier", verifier);
        form.add("redirect_uri", redirectUri);
        GoogleCalendarTokenResponse response = request(form);
        if (response.getRefreshToken() == null || response.getRefreshToken().isBlank() || response.getScope() == null
                || !java.util.Arrays.asList(response.getScope().split(" +")).contains(SCOPE)) {
            throw new PersonalCalendarException("Google не выдал запрошенные права и постоянный доступ. Повтори /calendar_connect.");
        }
        return response;
    }

    public GoogleCalendarTokenResponse refresh(String refreshToken) {
        var form = credentials();
        form.add("grant_type", "refresh_token");
        form.add("refresh_token", refreshToken);
        return request(form);
    }

    private LinkedMultiValueMap<String, String> credentials() {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("client_id", settings.getClientId());
        form.add("client_secret", settings.getClientSecret());
        return form;
    }

    private GoogleCalendarTokenResponse request(LinkedMultiValueMap<String, String> form) {
        try {
            var result = client.post().uri("/token").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form).retrieve().body(GoogleCalendarTokenResponse.class);
            if (result == null || result.getAccessToken() == null || result.getAccessToken().isBlank()
                    || result.getExpiresIn() == null || result.getExpiresIn() < 60 || result.getExpiresIn() > 86400) {
                throw new PersonalCalendarException("Google не выдал корректный доступ к календарю. Повтори /calendar_connect.");
            }
            return result;
        } catch (RestClientException | org.springframework.http.converter.HttpMessageConversionException failure) {
            throw new PersonalCalendarException("Не удалось получить или обновить доступ Google. Повтори /calendar_connect.");
        }
    }
}
