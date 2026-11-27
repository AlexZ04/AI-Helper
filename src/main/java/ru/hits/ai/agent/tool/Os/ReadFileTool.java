package ru.hits.ai.agent.tool.Os;


import java.nio.charset.StandardCharsets;
import java.nio.file.*;

import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;

import tools.jackson.databind.JsonNode;

import java.nio.file.Path;

import java.util.List;
import java.util.Map;
@Component
public class ReadFileTool implements Tool {
    private static final int MAX_BYTES = 256 * 1024;

    @Override public String getName() { return "read_file"; }

    @Override public String getDescription() {
        return "Читает текстовый файл из /workspace. Большие файлы обрезаются до 256 KB.";
    }

    @Override public Map<String, Object> getParameters() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "path", Map.of("type", "string",
                                "description", "Путь относительно /workspace"),
                        "max_bytes", Map.of("type", "integer",
                                "default", MAX_BYTES, "minimum", 1, "maximum", MAX_BYTES)
                ),
                "required", List.of("path")
        );
    }

    @Override public String execute(JsonNode args, ToolExecutionContext ctx) {
        Path p;
        try { p = ShellRunner.safeResolve(args.get("path").asText()); }
        catch (Exception e) { return "ERROR: " + e.getMessage(); }

        if (!Files.exists(p)) return "ERROR: not found: " + args.get("path").asText();
        if (!Files.isRegularFile(p)) return "ERROR: not a regular file";

        try {
            int limit = Math.min(MAX_BYTES, args.path("max_bytes").asInt(MAX_BYTES));
            long size = Files.size(p);
            byte[] bytes;
            try (var in = Files.newInputStream(p)) {
                bytes = in.readNBytes(limit);
            }
            String text = new String(bytes, StandardCharsets.UTF_8);
            String header = "path: " + args.get("path").asText() + "\n"
                    + "size_bytes: " + size + "\n"
                    + (size > limit ? "truncated: true (showing " + limit + " bytes)\n" : "");
            return header + "--- content ---\n" + text;
        } catch (Exception e) {
            return "ERROR: " + e.getMessage();
        }
    }
}
