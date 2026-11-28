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
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class WriteFileTool implements Tool {

    private final ShellRunner shellRunner;

    @Override public String getName() { return "write_file"; }

    @Override public String getDescription() {
        return "Creates or overwrites a UTF-8 text file in /workspace. Content is limited to 1 MiB.";
    }

    @Override public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of(
                "path", Map.of("type", "string", "description", "Path relative to /workspace."),
                "content", Map.of("type", "string", "description", "UTF-8 text to write."),
                "overwrite", Map.of("type", "boolean", "default", false,
                        "description", "Allow replacing an existing file."),
                "create_dirs", Map.of("type", "boolean", "default", true,
                        "description", "Create parent directories if they don't exist.")
        ), "required", List.of("path", "content"));
    }

    @Override public String execute(JsonNode args, ToolExecutionContext ctx) {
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