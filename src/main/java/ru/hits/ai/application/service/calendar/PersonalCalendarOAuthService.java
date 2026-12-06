package ru.hits.ai.application.service.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;
import ru.hits.ai.client.calendar.GoogleCalendarClient;
import ru.hits.ai.client.calendar.GoogleCalendarOAuthClient;
import ru.hits.ai.client.calendar.PersonalCalendarException;
import ru.hits.ai.domain.entity.calendar.PersonalCalendarAuthorization;
import ru.hits.ai.domain.repository.PersonalCalendarAuthorizationRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class PersonalCalendarOAuthService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final PersonalCalendarSettings settings;
    private final PersonalCalendarAuthorizationRepository authorizations;
    private final PersonalCalendarTokenCipher cipher;
    private final GoogleCalendarOAuthClient oauth;
    private final PersonalCalendarTokenService tokens;
    private final GoogleCalendarClient calendar;

    @Transactional
    public String connectMessage(String subject) {
        return "Подключи свой Google Calendar по ссылке:\n" + connectUrl(subject)
                + "\n\nСсылка действует 10 минут. Открывай только последнюю полученную ссылку: предыдущая больше не действует. "
                + "Не пересылай её другим людям. Выбери свой Google-аккаунт.";
    }

    @Transactional
    public String connectUrl(String subject) {
        if (!settings.isConfigured()) {
            throw new PersonalCalendarException("Администратор ещё не настроил OAuth Google Calendar. Нужны Web application client ID, secret и ключ шифрования.");
        }
        String state = randomToken();
        String verifier = randomToken();
        var pending = authorizations.findLockedBySubject(subject).orElseGet(PersonalCalendarAuthorization::new);
        pending.setSubject(subject);
        pending.setStateHash(HexFormat.of().formatHex(digest(state)));
        pending.setVerifierCiphertext(cipher.encrypt(subject, "verifier", verifier));
        pending.setRedirectUri(settings.getRedirectUri());
        pending.setExpiresAt(Instant.now().plusSeconds(600));
        pending.setUsedAt(null);
        authorizations.saveAndFlush(pending);
        return UriComponentsBuilder.fromUriString("https://accounts.google.com/o/oauth2/v2/auth")
                .queryParam("client_id", settings.getClientId()).queryParam("redirect_uri", settings.getRedirectUri())
                .queryParam("response_type", "code").queryParam("scope", GoogleCalendarOAuthClient.SCOPE)
                .queryParam("access_type", "offline").queryParam("prompt", "consent select_account")
                .queryParam("state", state).queryParam("code_challenge", Base64.getUrlEncoder().withoutPadding().encodeToString(digest(verifier)))
                .queryParam("code_challenge_method", "S256").build().encode().toUriString();
    }

    @Transactional(noRollbackFor = PersonalCalendarException.class)
    public void complete(String state, String code, String error) {
        if (state == null || !state.matches("[A-Za-z0-9_-]{43}")) throw invalidLink();
        var pending = authorizations.findLockedByStateHash(HexFormat.of().formatHex(digest(state)))
                .orElseThrow(() -> new PersonalCalendarException("Ссылка подключения не найдена в этом экземпляре приложения. "
                        + "Она могла быть заменена новой или открыта через callback другого компьютера. "
                        + "Проверь redirect-uri и туннель, затем выполни /calendar_connect."));
        if (pending.getUsedAt() != null || !pending.getExpiresAt().isAfter(Instant.now())) throw invalidLink();
        pending.setUsedAt(Instant.now());
        authorizations.flush();
        try {
            if (error != null || code == null || code.isBlank() || code.length() > 2048) {
                throw new PersonalCalendarException("Доступ Google не предоставлен. Выполни /calendar_connect ещё раз.");
            }
            String subject = pending.getSubject();
            String verifier = cipher.decrypt(subject, "verifier", pending.getVerifierCiphertext());
            var result = oauth.exchange(code, verifier, pending.getRedirectUri());
            calendar.verifyAccess(result.getAccessToken());
            tokens.connect(subject, result);
        } catch (PersonalCalendarException failure) {
            throw failure;
        } catch (RuntimeException failure) {
            throw new PersonalCalendarException("Не удалось сохранить подключение. Выполни /calendar_connect ещё раз.");
        }
    }

    @Transactional
    public void disconnect(String subject) {
        authorizations.findLockedBySubject(subject).ifPresent(pending -> {
            pending.setUsedAt(Instant.now());
            pending.setExpiresAt(Instant.now());
        });
        tokens.disconnect(subject);
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private byte[] digest(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256 недоступен");
        }
    }

    private PersonalCalendarException invalidLink() {
        return new PersonalCalendarException("Ссылка подключения недействительна или истекла. Выполни /calendar_connect ещё раз.");
    }
}
