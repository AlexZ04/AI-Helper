package ru.hits.ai.application.service.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.hits.ai.application.models.calendar.GoogleCalendarTokenResponse;
import ru.hits.ai.client.calendar.GoogleCalendarOAuthClient;
import ru.hits.ai.client.calendar.PersonalCalendarException;
import ru.hits.ai.domain.entity.calendar.PersonalCalendarConnection;
import ru.hits.ai.domain.repository.PersonalCalendarConnectionRepository;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class PersonalCalendarTokenService {

    private final PersonalCalendarConnectionRepository connections;
    private final PersonalCalendarTokenCipher cipher;
    private final GoogleCalendarOAuthClient oauth;

    @Transactional(readOnly = true)
    public boolean isConnected(String subject) {
        return connections.existsById(subject);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String accessToken(String subject) {
        var connection = connections.findLockedBySubject(subject)
                .orElseThrow(() -> new PersonalCalendarException("Твой Google Calendar не подключён. Выполни /calendar_connect."));
        if (connection.getAccessTokenCiphertext() != null && connection.getAccessTokenExpiresAt() != null
                && connection.getAccessTokenExpiresAt().isAfter(Instant.now().plusSeconds(60))) {
            return cipher.decrypt(subject, "access", connection.getAccessTokenCiphertext());
        }
        String refreshToken = cipher.decrypt(subject, "refresh", connection.getRefreshTokenCiphertext());
        var result = oauth.refresh(refreshToken);
        apply(connection, result);
        return result.getAccessToken();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void connect(String subject, GoogleCalendarTokenResponse result) {
        var connection = connections.findLockedBySubject(subject).orElseGet(PersonalCalendarConnection::new);
        connection.setSubject(subject);
        connection.setRefreshTokenCiphertext(cipher.encrypt(subject, "refresh", result.getRefreshToken()));
        apply(connection, result);
        connections.saveAndFlush(connection);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void invalidate(String subject) {
        connections.findLockedBySubject(subject).ifPresent(connection -> {
            connection.setAccessTokenCiphertext(null);
            connection.setAccessTokenExpiresAt(null);
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void disconnect(String subject) {
        connections.findLockedBySubject(subject).ifPresent(connections::delete);
    }

    private void apply(PersonalCalendarConnection connection, GoogleCalendarTokenResponse result) {
        String subject = connection.getSubject();
        connection.setAccessTokenCiphertext(cipher.encrypt(subject, "access", result.getAccessToken()));
        connection.setAccessTokenExpiresAt(Instant.now().plusSeconds(result.getExpiresIn()));
        connection.setUpdatedAt(Instant.now());
        if (result.getRefreshToken() != null && !result.getRefreshToken().isBlank()) {
            connection.setRefreshTokenCiphertext(cipher.encrypt(subject, "refresh", result.getRefreshToken()));
        }
    }
}
