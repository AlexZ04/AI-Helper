package ru.hits.ai.application.service.calendar;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.AssertTrue;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.time.DateTimeException;
import java.time.ZoneId;

@Getter
@Setter
@Component
@Validated
@ConfigurationProperties(prefix = "ai-helper.personal-calendar")
public class PersonalCalendarSettings {

    private String clientId;
    private String clientSecret;
    private String encryptionKey;

    @NotBlank
    private String redirectUri;

    @jakarta.validation.constraints.Min(1024)
    @jakarta.validation.constraints.Max(65535)
    private int callbackPort;
    private boolean callbackEnabled;

    @NotBlank
    private String calendarId;

    @NotBlank
    private String timezone;

    public boolean isConfigured() {
        return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank()
                && encryptionKey != null && !encryptionKey.isBlank();
    }

    @AssertTrue(message = "Личный календарь: timezone должен быть часовым поясом IANA")
    public boolean isTimezoneValid() {
        try {
            ZoneId.of(timezone);
            return true;
        } catch (DateTimeException | NullPointerException failure) {
            return false;
        }
    }

    @AssertTrue(message = "Google Calendar: redirect-uri должен быть HTTPS или локальным HTTP callback")
    public boolean isRedirectValid() {
        try {
            var uri = java.net.URI.create(redirectUri);
            boolean local = "127.0.0.1".equals(uri.getHost()) || "localhost".equals(uri.getHost());
            return uri.getHost() != null && uri.getUserInfo() == null && uri.getQuery() == null && uri.getFragment() == null
                    && "/oauth/google-calendar/callback".equals(uri.getPath())
                    && ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()) && local);
        } catch (IllegalArgumentException | NullPointerException failure) {
            return false;
        }
    }
}
