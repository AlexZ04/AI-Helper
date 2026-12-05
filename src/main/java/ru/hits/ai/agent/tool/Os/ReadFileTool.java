package ru.hits.ai.agent.tool.os;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/**
 * Читает файл из рабочего каталога песочницы.
 */
@Component
@RequiredArgsConstructor
public class ReadFileTool implements Tool {

    private static final int MAX_BYTES = 256 * 1024;
    private final ShellRunner shellRunner;

    @Override
    public String getName() {
        return "read_file";
    }

    @Override
    public String getDescription() {
        return "Читает текстовый файл в /workspace. Предел размера результата — 256 КиБ.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of(
                "path", Map.of("type", "string", "description", "Путь относительно /workspace."),
                "max_bytes", Map.of("type", "integer", "default", MAX_BYTES,
                        "minimum", 1, "maximum", MAX_BYTES,
                        "description", "Максимальное число байтов для чтения.")
        ), "required", List.of("path"));
    }

    @Override
    public String execute(JsonNode args, ToolExecutionContext ctx) {
        String rel = args.path("path").asString("");
        if (rel == null || rel.isBlank()) return "ERROR: empty path";
        int limit = Math.min(MAX_BYTES, Math.max(1, args.path("max_bytes").asInt(MAX_BYTES)));
        try {
            var r = shellRunner.runOp(Map.of("op", "read_file", "path", rel, "max_bytes", limit));
            if (r.exitCode() != 0) return "ERROR: " + r.stderr().trim();
            return r.stdout();
        } catch (Exception e) {
            return "ERROR: " + e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }
}
