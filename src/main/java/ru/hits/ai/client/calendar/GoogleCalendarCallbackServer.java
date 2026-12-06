package ru.hits.ai.client.calendar;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;
import ru.hits.ai.application.service.calendar.PersonalCalendarOAuthService;
import ru.hits.ai.application.service.calendar.PersonalCalendarSettings;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Component
@RequiredArgsConstructor
public class GoogleCalendarCallbackServer {

    private static final String PATH = "/oauth/google-calendar/callback";
    private final PersonalCalendarSettings settings;
    private final PersonalCalendarOAuthService oauth;
    private HttpServer server;
    private ExecutorService executor;

    @PostConstruct
    void start() throws IOException {
        if (!settings.isConfigured() || !settings.isCallbackEnabled()) return;
        server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), settings.getCallbackPort()), 16);
        executor = Executors.newFixedThreadPool(2);
        server.setExecutor(executor);
        server.createContext(PATH, this::callback);
        server.start();
    }

    private void callback(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!PATH.equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 404, "Страница не найдена.");
                return;
            }
            if (!"GET".equals(exchange.getRequestMethod())) {
                respond(exchange, 405, "Используй ссылку подключения из своего чата.");
                return;
            }
            try {
                Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
                oauth.complete(query.get("state"), query.get("code"), query.get("error"));
                respond(exchange, 200, "Твой Google Calendar подключён. Вернись в свой чат или CLI и попроси показать события.");
            } catch (PersonalCalendarException failure) {
                respond(exchange, 400, failure.getMessage());
            } catch (RuntimeException failure) {
                respond(exchange, 400, "Не удалось завершить подключение. Запроси новую ссылку командой /calendar_connect.");
            }
        }
    }

    private Map<String, String> parseQuery(String query) {
        if (query == null || query.length() > 8192) throw new IllegalArgumentException();
        Map<String, String> values = new HashMap<>();
        for (String part : query.split("&")) {
            String[] pair = part.split("=", 2);
            if (pair.length != 2) throw new IllegalArgumentException();
            String name = URLDecoder.decode(pair[0], StandardCharsets.UTF_8);
            String value = URLDecoder.decode(pair[1], StandardCharsets.UTF_8);
            if (values.putIfAbsent(name, value) != null) throw new IllegalArgumentException();
        }
        return values;
    }

    private void respond(HttpExchange exchange, int status, String message) throws IOException {
        String html = "<!doctype html><html lang=\"ru\"><meta charset=\"utf-8\"><title>Google Calendar</title><p>"
                + HtmlUtils.htmlEscape(message) + "</p></html>";
        byte[] body = html.getBytes(StandardCharsets.UTF_8);
        var headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "text/html; charset=utf-8");
        headers.set("Cache-Control", "no-store");
        headers.set("Referrer-Policy", "no-referrer");
        headers.set("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }

    @PreDestroy
    void stop() {
        if (server != null) server.stop(0);
        if (executor != null) executor.shutdownNow();
    }
}
