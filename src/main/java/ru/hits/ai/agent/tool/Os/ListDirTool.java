package ru.hits.ai.agent.tool.os;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import tools.jackson.databind.JsonNode;

import java.util.Map;

/**
 * Показывает структуру рабочего каталога песочницы.
 */
@Component
@RequiredArgsConstructor
public class ListDirTool implements Tool {

    private final ShellRunner shellRunner;

    @Override
    public String getName() {
        return "list_dir";
    }

    @Override
    public String getDescription() {
        return "Перечисляет файлы и каталоги в /workspace. Поддерживает рекурсивный обход до заданной глубины.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of(
                "path", Map.of("type", "string", "default", ".",
                        "description", "Путь относительно /workspace."),
                "recursive", Map.of("type", "boolean", "default", false,
                        "description", "Обходить каталоги рекурсивно."),
                "max_depth", Map.of("type", "integer", "default", 3, "minimum", 1, "maximum", 10,
                        "description", "Максимальная глубина обхода. Учитывается только при recursive=true."),
                "max_entries", Map.of("type", "integer", "default", 500, "minimum", 1, "maximum", 5000,
                        "description", "Максимальное число элементов в результате.")
        ));
    }

    @Override
    public String execute(JsonNode args, ToolExecutionContext ctx) {
        String rel = args.path("path").asString(".");
        if (rel == null || rel.isBlank()) rel = ".";
        boolean recursive = args.path("recursive").asBoolean(false);
        int maxDepth = Math.min(10, Math.max(1, args.path("max_depth").asInt(3)));
        int maxEntries = Math.min(5000, Math.max(1, args.path("max_entries").asInt(500)));
        try {
            var r = shellRunner.runOp(Map.of(
                    "op", "list_dir", "path", rel, "recursive", recursive,
                    "max_depth", maxDepth, "max_entries", maxEntries));
            if (r.exitCode() != 0) return "ERROR: " + r.stderr().trim();
            return r.stdout();
        } catch (Exception e) {
            return "ERROR: " + e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }
}