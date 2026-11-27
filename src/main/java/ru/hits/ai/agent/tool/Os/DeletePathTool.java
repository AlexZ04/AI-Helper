package ru.hits.ai.agent.tool.Os;

import java.nio.file.*;
import java.util.*;

import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;

import tools.jackson.databind.JsonNode;

import java.nio.file.Path;
import java.util.Map;

@Component
public class DeletePathTool implements Tool {
    @Override public String getName() { return "delete_path"; }

    @Override public String getDescription() {
        return "Deletes a file or directory in /workspace. Supports recursive deletion.";
    }

    @Override public Map<String, Object> getParameters() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "path", Map.of("type", "string"),
                        "recursive", Map.of("type", "boolean", "default", false,
                                "description", "Delete the directory and all its contents.")
                ),
                "required", List.of("path")
        );
    }

    @Override public String execute(JsonNode args, ToolExecutionContext ctx) {
        Path p;
        try { p = ShellRunner.safeResolve(args.get("path").asText()); }
        catch (Exception e) { return "ERROR: " + e.getMessage(); }

        if (p.equals(ShellRunner.WORKSPACE))
            return "ERROR: refusing to delete /workspace itself";

        boolean recursive = args.path("recursive").asBoolean(false);
        try {
            if (!Files.exists(p)) return "ERROR: not found";
            if (Files.isDirectory(p)) {
                if (!recursive) return "ERROR: is a directory (recursive=true required)";
                try (var s = Files.walk(p)) {
                    s.sorted(Comparator.reverseOrder()).forEach(f -> {
                        try { Files.delete(f); } catch (Exception ignored) {}
                    });
                }
            } else {
                Files.delete(p);
            }
            return "OK: deleted " + args.get("path").asText();
        } catch (Exception e) {
            return "ERROR: " + e.getMessage();
        }
    }
}