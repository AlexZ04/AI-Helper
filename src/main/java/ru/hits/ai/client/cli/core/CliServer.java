package ru.hits.ai.client.cli.core;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import ru.hits.ai.client.cli.protocol.CliEventType;
import ru.hits.ai.client.cli.settings.CliSettings;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Objects;

/**
 * Принимает локальное подключение терминала к уже запущенному приложению.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ai-helper.cli", name = "enabled", havingValue = "true")
public class CliServer {

    static final String HOST = "127.0.0.1";
    static final int HANDSHAKE_TIMEOUT_MILLIS = 5000;

    private final CliSettings settings;
    private final CliSessionRunner sessions;

    @Value("${AGENT_ACCESS_KEY:}")
    private String accessKey;

    private ServerSocket listener;
    private Socket activeClient;

    @EventListener(ApplicationReadyEvent.class)
    public synchronized void start() throws IOException {
        if (accessKey.isBlank()) {
            log.warn("Локальный CLI отключён: укажите AGENT_ACCESS_KEY.");
            return;
        }

        ServerSocket server = new ServerSocket();
        try {
            server.bind(new InetSocketAddress(HOST, settings.getPort()));
        } catch (IOException failure) {
            server.close();
            throw new IOException("Не удалось открыть локальный порт CLI " + settings.getPort(), failure);
        }
        listener = server;
        Thread.ofVirtual().name("cli-listener").start(() -> acceptConnections(server));
        log.info("CLI принимает подключения на {}:{}", HOST, settings.getPort());
    }

    private void acceptConnections(ServerSocket server) {
        while (!server.isClosed()) {
            try {
                Socket client = server.accept();
                synchronized (this) {
                    if (server.isClosed() || activeClient != null) {
                        rejectConnection(client);
                        continue;
                    }
                    activeClient = client;
                }
                Thread.ofVirtual().name("cli-session").start(() -> handleConnection(client));
            } catch (IOException failure) {
                if (!server.isClosed()) {
                    log.warn("Ошибка при подключении CLI: {}", failure.getClass().getSimpleName());
                }
            }
        }
    }

    private void rejectConnection(Socket client) {
        try (client) {
            new CliConnectionService(client).sendMessage(CliEventType.ERROR, "К AI-Helper уже подключён терминал.");
        } catch (IOException | UncheckedIOException ignored) {
            log.debug("Клиент CLI отключился до получения ответа.");
        }
    }

    private void handleConnection(Socket client) {
        try (client) {
            client.setSoTimeout(HANDSHAKE_TIMEOUT_MILLIS);
            var connection = new CliConnectionService(client);
            var auth = connection.receiveMessage();
            if (auth.getEventType() != CliEventType.AUTH || !matchesKey(auth.getText())) {
                connection.sendMessage(CliEventType.ERROR, "Ключ доступа CLI не совпадает. Проверьте AGENT_ACCESS_KEY.");
                return;
            }
            connection.sendMessage(CliEventType.READY, Objects.requireNonNullElse(settings.getAnsi(), "auto"));
            connection.sendMessage(CliEventType.HISTORY, settings.getHistoryFile());
            client.setSoTimeout(0);
            sessions.run(connection);
        } catch (IOException | UncheckedIOException failure) {
            log.debug("Подключение CLI закрыто: {}", failure.getClass().getSimpleName());
        } finally {
            synchronized (this) {
                activeClient = null;
            }
        }
    }

    private boolean matchesKey(String supplied) {
        return MessageDigest.isEqual(accessKey.getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8));
    }

    @PreDestroy
    public synchronized void stop() throws IOException {
        if (listener != null) {
            listener.close();
        }
        if (activeClient != null) {
            activeClient.close();
        }
    }
}
