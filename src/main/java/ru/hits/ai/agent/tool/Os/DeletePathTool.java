package ru.hits.ai.agent.tool.os;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/**
 * Удаляет указанный файл или каталог внутри рабочего пространства песочницы.
 */
@Component
@RequiredArgsConstructor
public class DeletePathTool implements Tool {

    private final ShellRunner shellRunner;

    @Override
    public String getName() {
        return "delete_path";
    }

    @Override
    public String getDescription() {
        return "Удаляет файл или каталог в /workspace. Поддерживает рекурсивное удаление.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of(
                "path", Map.of("type", "string", "description", "Путь относительно /workspace."),
                "recursive", Map.of("type", "boolean", "default", false,
                        "description", "Удалить каталог вместе со всем содержимым.")
        ), "required", List.of("path"));
    }

    @Override
    public String execute(JsonNode args, ToolExecutionContext ctx) {
        String rel = args.path("path").asString("");
        if (rel == null || rel.isBlank()) return "ERROR: empty path";
        boolean recursive = args.path("recursive").asBoolean(false);
        try {
            var r = shellRunner.runOp(Map.of(
                    "op", "delete_path", "path", rel, "recursive", recursive));
            if (r.exitCode() != 0) return "ERROR: " + r.stderr().trim();
            return r.stdout().trim();
        } catch (Exception e) {
            return "ERROR: " + e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }
}