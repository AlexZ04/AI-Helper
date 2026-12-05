package ru.hits.ai.agent.tool.os;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/**
 * Записывает содержимое файла в рабочем каталоге песочницы.
 */
@Component
@RequiredArgsConstructor
public class WriteFileTool implements Tool {

    private final ShellRunner shellRunner;

    @Override
    public String getName() {
        return "write_file";
    }

    @Override
    public String getDescription() {
        return "Создаёт или перезаписывает текстовый файл UTF-8 в /workspace. Предел размера содержимого — 1 МиБ.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of(
                "path", Map.of("type", "string", "description", "Путь относительно /workspace."),
                "content", Map.of("type", "string", "description", "Текст в кодировке UTF-8 для записи."),
                "overwrite", Map.of("type", "boolean", "default", false,
                        "description", "Разрешить перезапись существующего файла."),
                "create_dirs", Map.of("type", "boolean", "default", true,
                        "description", "Создать недостающие родительские каталоги.")
        ), "required", List.of("path", "content"));
    }

    @Override
    public String execute(JsonNode args, ToolExecutionContext ctx) {
        String rel = args.path("path").asString("");
        if (rel == null || rel.isBlank()) return "ERROR: empty path";
        String content = args.path("content").asString("");
        boolean overwrite = args.path("overwrite").asBoolean(false);
        boolean createDirs = args.path("create_dirs").asBoolean(true);
        try {
            var r = shellRunner.runOp(Map.of(
                    "op", "write_file", "path", rel, "content", content,
                    "overwrite", overwrite, "create_dirs", createDirs));
            if (r.exitCode() != 0) return "ERROR: " + r.stderr().trim();
            return r.stdout().trim();
        } catch (Exception e) {
            return "ERROR: " + e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }
}