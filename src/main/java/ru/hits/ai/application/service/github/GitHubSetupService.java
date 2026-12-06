package ru.hits.ai.application.service.github;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.MessageRole;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.session.SessionHistory;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.session.SessionHistoryService;
import ru.hits.ai.application.service.session.SessionService;
import ru.hits.ai.application.utils.AgentMessageUtils;
import ru.hits.ai.client.github.GitHubApiClient;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Управляет подключением токена GitHub и перехватывает сообщения с данными для настройки.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GitHubSetupService {

    private static final Duration PENDING_TTL = Duration.ofMinutes(15);
    private static final Pattern TOKEN_PATTERN =
            Pattern.compile("\\b(?:github_pat_[A-Za-z0-9_]{20,}|gh[pousr]_[A-Za-z0-9]{30,})\\b");
    private static final Pattern TOKEN_FORMAT =
            Pattern.compile("(?:github_pat_[A-Za-z0-9_]{20,}|gh[pousr]_[A-Za-z0-9]{30,})");
    private static final Pattern ENV_LINE = Pattern.compile("(?m)^GITHUB_TOKEN=.*$");
    private static final Set<String> CANCEL_WORDS = Set.of("/cancel", "отмена", "cancel");

    private final String ASK_TOKEN_INSTRUCTION =
            "GitHub не настроен. Попроси у пользователя fine-grained PAT с github.com/settings/personal-access-tokens/new. "
                    + "Для просмотра нужны права чтения Contents, Issues и Pull requests. "
                    + "Для редактирования файлов и открытия PR нужны права Contents и Pull requests на чтение и запись. "
                    + "Попроси прислать токен следующим сообщением целиком, без дополнительного текста, и предупреди: "
                    + "следующее сообщение обработает приложение, к языковой модели оно не попадёт. "
                    + "Отменить ожидание можно словом «отмена» или командой /cancel.";
    private final String WAITING =
            "Жду токен GitHub. Пришлите его следующим сообщением целиком, без дополнительного текста, "
                    + "или напишите /cancel, чтобы отменить подключение.";
    private final String CANCELLED = "Подключение GitHub отменено. Запросите GitHub снова, когда решите подключить токен.";
    private final String CONNECTED = "GitHub подключён: %s. Токен сохранён в .env — повторите запрос к GitHub.";
    private final String CONNECTED_RUNTIME =
            "GitHub подключён: %s. Токен действует до перезапуска приложения: записать его в .env не удалось.";
    private final String REJECTED =
            "GitHub отклонил токен. Пришлите персональный токен доступа целиком ещё раз или напишите /cancel.";

    private final GitHubApiClient gitHubApiClient;
    private final SessionService sessionService;
    private final SessionHistoryService sessionHistoryService;

    private final ConcurrentHashMap<String, Instant> pendingTokens = new ConcurrentHashMap<>();

    @Value("${ai-helper.github.base-url}")
    private String baseUrl;

    @Value("${ai-helper.github.read-timeout-seconds}")
    private long readTimeoutSeconds;

    private RestClient probe;

    @PostConstruct
    void initialize() {
        var httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        var factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(readTimeoutSeconds));
        probe = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .defaultHeader("Accept", "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .build();
    }

    public String tokenPrompt(ToolExecutionContext context) {
        if (gitHubApiClient.isConfigured()) {
            return null;
        }
        pendingTokens.put(key(context.getPlatform(), context.getPlatformUserId()), Instant.now());
        return ASK_TOKEN_INSTRUCTION;
    }

    @Transactional
    public Optional<String> intercept(SessionPlatform platform, String userId, String text) {
        String userKey = key(platform, userId);
        String value = Objects.requireNonNullElse(text, "").strip();
        String editCommand = AgentCommands.GITHUB_EDIT.getValue();
        if (editCommand.equals(value.split("\\s+", 2)[0])) {
            return Optional.empty();
        }
        Matcher token = TOKEN_PATTERN.matcher(value);
        if (token.find()) {
            return Optional.of(connect(token.group(), userKey, platform, userId));
        }

        Instant marked = pendingTokens.get(userKey);
        if (marked == null || marked.plus(PENDING_TTL).isBefore(Instant.now())) {
            pendingTokens.remove(userKey);
            return Optional.empty();
        }
        if (CANCEL_WORDS.contains(value.toLowerCase(Locale.ROOT))) {
            pendingTokens.remove(userKey);
            return Optional.of(CANCELLED);
        }
        return Optional.of(WAITING);
    }

    private String connect(String token, String userKey, SessionPlatform platform, String userId) {
        String login;
        try {
            login = validate(token);
        } catch (IOException failure) {
            return REJECTED;
        }
        boolean stored = storeToken(token);
        gitHubApiClient.applyToken(token);
        pendingTokens.remove(userKey);
        recordConnection(platform, userId, login);
        return stored ? CONNECTED.formatted(login) : CONNECTED_RUNTIME.formatted(login);
    }

    private void recordConnection(SessionPlatform platform, String userId, String login) {
        try {
            UUID sessionId = sessionService.getOrCreateActiveSession(platform, userId);
            SessionHistory history = sessionHistoryService.loadHistoryForUpdate(sessionId);
            sessionHistoryService.appendMessages(sessionId, history.getModelAlias(), history.getLastSequenceNumber(),
                    List.of(
                            AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(),
                                    "[Приложение: пользователь прислал токен GitHub отдельным сообщением. Токен проверен и подключён, "
                                            + "логин " + login + ". Инструменты github_* теперь доступны.]"),
                            AgentMessageUtils.createMessage(MessageRole.ASSISTANT.toApiValue(),
                                    "GitHub подключён: " + login + ". Токен сохранён в .env.")));
        } catch (RuntimeException failure) {
            log.warn("Не удалось записать подключение GitHub в историю: {}", failure.getClass().getSimpleName());
        }
    }

    private String validate(String token) throws IOException {
        if (!TOKEN_FORMAT.matcher(token).matches()) {
            throw new IOException("Некорректный формат токена.");
        }
        try {
            JsonNode user = probe.get()
                    .uri("/user")
                    .header("Authorization", "Bearer " + token)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(JsonNode.class);
            String login = user == null ? "" : user.path("login").asString("");
            if (!StringUtils.hasText(login)) {
                throw new IOException("GitHub не вернул данные пользователя.");
            }
            return login;
        } catch (RestClientResponseException failure) {
            int status = failure.getStatusCode().value();
            if (status == 401) {
                throw new IOException("GitHub отклонил токен.");
            }
            if (status == 403) {
                throw new IOException("GitHub ограничил запрос: исчерпан лимит или у токена нет прав.");
            }
            throw new IOException("GitHub не смог выполнить запрос.");
        } catch (ResourceAccessException failure) {
            throw new IOException("Не удалось связаться с GitHub.");
        } catch (RestClientException failure) {
            throw new IOException("Не удалось обработать ответ GitHub.");
        }
    }

    private boolean storeToken(String token) {
        try {
            Path env = Path.of(".env");
            String content = Files.exists(env) ? Files.readString(env, StandardCharsets.UTF_8) : "";
            String line = "GITHUB_TOKEN=" + token;
            String updated = ENV_LINE.matcher(content).find()
                    ? ENV_LINE.matcher(content).replaceFirst(Matcher.quoteReplacement(line))
                    : content.stripTrailing().isEmpty() ? line + "\r\n" : content.stripTrailing() + "\r\n" + line + "\r\n";
            Path temporary = env.resolveSibling(".env.tmp");
            Files.writeString(temporary, updated, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, env, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, env, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException | RuntimeException failure) {
            log.warn("Не удалось записать GITHUB_TOKEN в .env: {}", failure.getClass().getSimpleName());
            return false;
        }
    }

    private String key(SessionPlatform platform, String userId) {
        return platform + ":" + userId;
    }
}
