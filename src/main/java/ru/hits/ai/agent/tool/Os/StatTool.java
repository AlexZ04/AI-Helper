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
@Component
public class StatTool implements Tool {
    @Override public String getName() { return "stat"; }

    @Override public String getDescription() {
        return "Returns the type, size, modification time, and permissions of a file or directory.";
    }

    @Override public Map<String, Object> getParameters() {
        return Map.of("type", "object",
                "properties", Map.of("path", Map.of("type", "string")),
                "required", List.of("path"));
    }

    @Override public String execute(JsonNode args, ToolExecutionContext ctx) {
        Path p;
        try { p = ShellRunner.safeResolve(args.get("path").asText()); }
        catch (Exception e) { return "ERROR: " + e.getMessage(); }

        if (!Files.exists(p)) return "exists: false";
        try {
            BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class);
            return "exists: true\n"
                    + "type: " + (a.isDirectory() ? "dir" : a.isRegularFile() ? "file" : "other") + "\n"
                    + "size: " + a.size() + "\n"
                    + "mtime: " + a.lastModifiedTime() + "\n"
                    + "readable: " + Files.isReadable(p) + "\n"
                    + "writable: " + Files.isWritable(p) + "\n"
                    + "executable: " + Files.isExecutable(p) + "\n";
        } catch (Exception e) {
            return "ERROR: " + e.getMessage();
        }
    }
}