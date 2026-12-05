package ru.hits.ai.application.service.mcp;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.service.tool.ToolExecutorService;
import ru.hits.ai.client.mcp.McpClient;
import ru.hits.ai.client.mcp.McpSettings;
import ru.hits.ai.client.mcp.McpToolBridge;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Подключается к настроенным MCP-серверам и предоставляет их инструменты агенту.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class McpConnectionService {

    private final McpSettings settings;
    private final ToolExecutorService toolExecutorService;
    private final ObjectMapper objectMapper;

    private final Map<String, McpClient> clients = new ConcurrentHashMap<>();
    private final Map<String, List<Tool>> serverTools = new ConcurrentHashMap<>();
    private ScheduledExecutorService connector;

    @PostConstruct
    void start() {
        if (!settings.isEnabled() || settings.getServers().isEmpty()) {
            return;
        }
        connector = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "mcp-connector");
            thread.setDaemon(true);
            return thread;
        });
        try {
            connector.submit(this::connectMissing).get(30, TimeUnit.SECONDS);
        } catch (InterruptedException | ExecutionException | TimeoutException failure) {
            log.warn("MCP: первое подключение не уложилось в 30 с, продолжаю в фоне");
        }
    }

    @PreDestroy
    void stop() {
        if (connector != null) {
            connector.shutdownNow();
        }
    }

    public List<Tool> getTools() {
        List<Tool> tools = new ArrayList<>();
        serverTools.values().forEach(tools::addAll);
        return tools;
    }

    private void connectMissing() {
        boolean missing = false;
        for (McpSettings.Server server : settings.getServers()) {
            if (clients.containsKey(server.getName())) {
                continue;
            }
            missing |= connect(server);
        }
        publish();
        if (missing) {
            connector.schedule(this::connectMissing, settings.getReconnectDelaySeconds(), TimeUnit.SECONDS);
        }
    }

    private boolean connect(McpSettings.Server server) {
        try {
            long timeoutSeconds = server.getRequestTimeoutSeconds() != null
                    ? server.getRequestTimeoutSeconds()
                    : settings.getRequestTimeoutSeconds();
            McpClient client = new McpClient(server.getName(), server.getUrl(), timeoutSeconds, objectMapper);
            client.initialize();
            List<Tool> bridges = new ArrayList<>();
            for (McpClient.McpToolDescription tool : client.listTools()) {
                bridges.add(new McpToolBridge(server.getName(), tool, client, objectMapper));
            }
            clients.put(server.getName(), client);
            serverTools.put(server.getName(), List.copyOf(bridges));
            log.info("MCP «{}»: зарегистрировано инструментов: {}", server.getName(), bridges.size());
            return false;
        } catch (IOException | RuntimeException failure) {
            clients.remove(server.getName());
            serverTools.remove(server.getName());
            log.warn("MCP «{}»: подключение не удалось: {}", server.getName(), failure.getMessage());
            return true;
        }
    }

    private void publish() {
        List<Tool> tools = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (List<Tool> bridges : serverTools.values()) {
            for (Tool tool : bridges) {
                if (names.add(tool.getName())) {
                    tools.add(tool);
                } else {
                    log.warn("MCP: инструмент {} пропущен, имя уже занято другим сервером", tool.getName());
                }
            }
        }
        toolExecutorService.refresh(List.copyOf(tools));
    }
}
