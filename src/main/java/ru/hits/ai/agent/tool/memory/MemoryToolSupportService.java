package ru.hits.ai.agent.tool.memory;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.application.enums.MemoryStatus;
import ru.hits.ai.application.models.memory.MemoryResult;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Передаёт результаты операций с памятью агенту и учитывает уже проверенные записи.
 */
@Component
@RequiredArgsConstructor
public class MemoryToolSupportService {

    private static final Pattern UUID_PATTERN = Pattern.compile("(?i)[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}");

    private final ObjectMapper objectMapper;

    public String respond(ToolExecutionContext context, MemoryResult result, String reviewedContent) {
        context.registerMemoryResult(result, reviewedContent);
        return objectMapper.writeValueAsString(result);
    }

    public String respond(MemoryStatus status) {
        return objectMapper.writeValueAsString(MemoryResult.createMemoryResultWithStatus(status));
    }

    public String readText(JsonNode arguments, String field) {
        JsonNode value = arguments.path(field);
        return value.isString() ? value.asString() : null;
    }

    public Integer readInteger(JsonNode arguments, String field) {
        JsonNode value = arguments.path(field);
        if (value.isMissingNode()) {
            return null;
        }
        return value.isIntegralNumber() && value.canConvertToInt() ? value.intValue() : -1;
    }

    public UUID readId(JsonNode arguments) {
        String text = readText(arguments, "id");
        return text != null && UUID_PATTERN.matcher(text).matches() ? UUID.fromString(text) : null;
    }

    public Map<String, Object> objectSchema(Map<String, Object> fields, String... required) {
        return Map.of("type", "object", "properties", fields, "required", List.of(required), "additionalProperties", false);
    }

    public Map<String, Object> field(String type, String description) {
        return Map.of("type", type, "description", description);
    }
}
