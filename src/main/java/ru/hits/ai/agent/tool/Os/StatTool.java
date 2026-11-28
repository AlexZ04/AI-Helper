package ru.hits.ai.agent.tool.Os;

import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;

import tools.jackson.databind.JsonNode;

import java.nio.file.Path;
import java.util.Map;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class StatTool implements Tool {

    private final ShellRunner shellRunner;

    @Override public String getName() { return "stat"; }

    @Override public String getDescription() {
        return "Returns the type, size, modification time, and permissions of a file or directory.";
    }

    @Override public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of(
                "path", Map.of("type", "string", "description", "Path relative to /workspace.")
        ), "required", List.of("path"));
    }

    @Override public String execute(JsonNode args, ToolExecutionContext ctx) {
        String rel = args.path("path").asString("");
        if (rel == null || rel.isBlank()) return "ERROR: empty path";
        try {
            var r = shellRunner.runOp(Map.of("op", "stat", "path", rel));
            if (r.exitCode() != 0) return "ERROR: " + r.stderr().trim();
            return r.stdout();
        } catch (Exception e) {
            return "ERROR: " + e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }
}