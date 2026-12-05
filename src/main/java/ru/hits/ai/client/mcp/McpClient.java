package ru.hits.ai.client.mcp;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Обменивается сообщениями с MCP-сервером и вызывает его инструменты.
 */
@Slf4j
public class McpClient {

    private static final String PROTOCOL_VERSION = "2025-06-18";
    private static final int MAX_RESULT_CHARS = 12_000;

    private final String serverName;
    private final RestClient client;
    private final ObjectMapper objectMapper;
    private final AtomicLong requestIds = new AtomicLong();
    private volatile String sessionId;

    public McpClient(String serverName, String url, long timeoutSeconds, ObjectMapper objectMapper) {
        this.serverName = serverName;
        this.objectMapper = objectMapper;
        var httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        var factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        this.client = RestClient.builder()
                .baseUrl(url)
                .requestFactory(factory)
                .build();
    }

    public String serverName() {
        return serverName;
    }

    public void initialize() throws IOException {
        ObjectNode params = objectMapper.createObjectNode();
        params.put("protocolVersion", PROTOCOL_VERSION);
        params.set("capabilities", objectMapper.createObjectNode());
        ObjectNode clientInfo = objectMapper.createObjectNode();
        clientInfo.put("name", "ai-helper").put("version", "1.0");
        params.set("clientInfo", clientInfo);
        JsonNode result = request("initialize", params, true);
        sendNotification("notifications/initialized");
        log.info("MCP «{}»: подключен, сервер {}", serverName,
                result.path("serverInfo").path("name").asString("без имени"));
    }

    public List<McpToolDescription> listTools() throws IOException {
        JsonNode tools = request("tools/list", null, true).path("tools");
        if (!tools.isArray()) {
            throw new IOException("MCP-сервер «" + serverName + "» не вернул список инструментов.");
        }
        List<McpToolDescription> descriptions = new ArrayList<>();
        for (JsonNode tool : tools) {
            String name = tool.path("name").asString("");
            if (!name.matches("[A-Za-z0-9_-]{1,64}")) {
                log.warn("MCP «{}»: пропущен инструмент с недопустимым именем", serverName);
                continue;
            }
            descriptions.add(new McpToolDescription(name, tool.path("description").asString(""),
                    tool.path("inputSchema")));
        }
        return descriptions;
    }

    public String callTool(String name, JsonNode arguments) throws IOException {
        ObjectNode params = objectMapper.createObjectNode();
        params.put("name", name);
        params.set("arguments", arguments == null || !arguments.isObject()
                ? objectMapper.createObjectNode() : arguments);
        JsonNode result = request("tools/call", params, true);

        StringBuilder text = new StringBuilder();
        for (JsonNode item : result.path("content")) {
            if (!text.isEmpty()) {
                text.append('\n');
            }
            text.append("text".equals(item.path("type").asString()) ? item.path("text").asString("") : item.toString());
        }
        if (result.path("isError").asBoolean(false)) {
            return "ERROR: " + (text.isEmpty() ? "MCP-инструмент вернул ошибку." : truncate(text.toString()));
        }
        return text.isEmpty() ? "MCP-инструмент «" + name + "» не вернул данных." : truncate(text.toString());
    }

    private String truncate(String value) {
        if (value.length() <= MAX_RESULT_CHARS) {
            return value;
        }
        return value.substring(0, MAX_RESULT_CHARS)
                + "\n…(результат обрезан: всего " + value.length() + " символов)";
    }

    private JsonNode request(String method, ObjectNode params, boolean retryOnExpiredSession) throws IOException {
        long id = requestIds.incrementAndGet();
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("jsonrpc", "2.0").put("id", id).put("method", method);
        if (params != null) {
            payload.set("params", params);
        }

        String body;
        try {
            RestClient.RequestBodySpec spec = client.post()
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                    .body(objectMapper.writeValueAsString(payload));
            if (sessionId != null) {
                spec = spec.header("Mcp-Session-Id", sessionId);
            }
            var response = spec.retrieve().toEntity(byte[].class);
            String header = response.getHeaders().getFirst("Mcp-Session-Id");
            if (header != null && !header.isBlank()) {
                sessionId = header;
            }
            body = response.getBody() == null ? null
                    : new String(response.getBody(), StandardCharsets.UTF_8);
        } catch (RestClientResponseException failure) {
            int status = failure.getStatusCode().value();
            if ((status == 404 || status == 400) && sessionId != null && retryOnExpiredSession) {
                sessionId = null;
                return request(method, params, false);
            }
            throw describeError(status);
        } catch (ResourceAccessException failure) {
            throw new IOException("MCP-сервер «" + serverName + "» недоступен.");
        } catch (RuntimeException failure) {
            throw new IOException("Не удалось обработать ответ MCP-сервера «" + serverName + "».");
        }

        JsonNode reply = parseReply(body, id);
        if (reply == null) {
            log.warn("MCP «{}»: неожиданный ответ на {}: {}", serverName, method,
                    body == null ? "тело отсутствует" : body.substring(0, Math.min(body.length(), 200)));
            throw new IOException("MCP-сервер «" + serverName + "» не ответил на запрос " + method + ".");
        }
        if (reply.has("error")) {
            throw new IOException("MCP-сервер «" + serverName + "»: "
                    + reply.path("error").path("message").asString("ошибка выполнения запроса."));
        }
        return reply.path("result");
    }

    private void sendNotification(String method) throws IOException {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("jsonrpc", "2.0").put("method", method);
        try {
            RestClient.RequestBodySpec spec = client.post()
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                    .body(objectMapper.writeValueAsString(payload));
            if (sessionId != null) {
                spec = spec.header("Mcp-Session-Id", sessionId);
            }
            spec.retrieve().toBodilessEntity();
        } catch (RestClientResponseException ignored) {

        } catch (ResourceAccessException failure) {
            throw new IOException("MCP-сервер «" + serverName + "» недоступен.");
        }
    }

    private JsonNode parseReply(String body, long id) {
        if (body == null || body.isBlank()) {
            return null;
        }
        JsonNode direct = tryParse(body);
        if (matchesId(direct, id)) {
            return direct;
        }
        if (direct != null && direct.isArray()) {
            for (JsonNode entry : direct) {
                if (matchesId(entry, id)) {
                    return entry;
                }
            }
        }
        for (String line : body.split("\\R")) {
            String data = line.strip();
            if (!data.startsWith("data:")) {
                continue;
            }
            JsonNode candidate = tryParse(data.substring(5).strip());
            if (matchesId(candidate, id)) {
                return candidate;
            }
        }
        return null;
    }

    private JsonNode tryParse(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.readTree(value);
        } catch (RuntimeException failure) {
            return null;
        }
    }

    private boolean matchesId(JsonNode node, long id) {
        return node != null && node.isObject() && node.path("id").asLong(-1) == id;
    }

    private IOException describeError(int status) {
        log.warn("MCP «{}»: HTTP {}", serverName, status);
        if (status == 401 || status == 403) {
            return new IOException("MCP-сервер «" + serverName + "» отклонил запрос: нет прав.");
        }
        if (status == 404) {
            return new IOException("MCP-сервер «" + serverName + "» не найден по настроенному адресу.");
        }
        return new IOException("MCP-сервер «" + serverName + "» вернул ошибку (HTTP " + status + ").");
    }

    public record McpToolDescription(String name, String description, JsonNode inputSchema) {
    }
}
