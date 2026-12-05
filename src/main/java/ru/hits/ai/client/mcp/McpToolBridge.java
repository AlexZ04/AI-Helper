package ru.hits.ai.client.mcp;

import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;

/**
 * Представляет внешний MCP-инструмент в виде стандартного инструмента агента.
 */
public class McpToolBridge implements Tool {

    private static final Map<String, Object> EMPTY_SCHEMA =
            Map.of("type", "object", "properties", Map.of(), "additionalProperties", false);

    private final String name;
    private final String description;
    private final Map<String, Object> parameters;
    private final McpClient client;
    private final String remoteName;

    public McpToolBridge(String serverName, McpClient.McpToolDescription tool, McpClient client,
                         ObjectMapper objectMapper) {
        this.name = sanitize(serverName, tool.name());
        this.description = tool.description().isBlank() ? "Инструмент внешнего MCP-сервера." : tool.description();
        this.parameters = toParameters(tool.inputSchema(), objectMapper);
        this.client = client;
        this.remoteName = tool.name();
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getDescription() {
        return description;
    }

    @Override
    public Map<String, Object> getParameters() {
        return parameters;
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        try {
            return client.callTool(remoteName, arguments);
        } catch (IOException failure) {
            return failure.getMessage();
        }
    }

    private static String sanitize(String server, String tool) {
        String combined = ("mcp_" + server + "_" + tool).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "_");
        return combined.length() <= 64 ? combined : combined.substring(0, 64);
    }

    private static Map<String, Object> toParameters(JsonNode schema, ObjectMapper objectMapper) {
        if (schema == null || !schema.isObject()) {
            return EMPTY_SCHEMA;
        }
        try {
            return objectMapper.convertValue(schema, new TypeReference<Map<String, Object>>() {
            });
        } catch (RuntimeException failure) {
            return EMPTY_SCHEMA;
        }
    }
}
