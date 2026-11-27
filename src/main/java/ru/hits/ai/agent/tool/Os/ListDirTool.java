package ru.hits.ai.agent.tool.Os;

import java.nio.file.*;

import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;

import tools.jackson.databind.JsonNode;

import java.nio.file.Path;
import java.util.Map;

import java.util.stream.Stream;
@Component
public class ListDirTool implements Tool {
    @Override public String getName() { return "list_dir"; }

    @Override public String getDescription() {
        return "Lists files and directories in /workspace. Supports recursive listing up to the specified depth.";
    }

    @Override public Map<String, Object> getParameters() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "path", Map.of("type", "string", "default", "."),
                        "recursive", Map.of("type", "boolean", "default", false),
                        "max_depth", Map.of("type", "integer", "default", 3,
                                "minimum", 1, "maximum", 10),
                        "max_entries", Map.of("type", "integer", "default", 500,
                                "minimum", 1, "maximum", 5000)
                )
        );
    }

    @Override public String execute(JsonNode args, ToolExecutionContext ctx) {
        Path root;
        try { root = ShellRunner.safeResolve(args.path("path").asText(".")); }
        catch (Exception e) { return "ERROR: " + e.getMessage(); }

        if (!Files.isDirectory(root)) return "ERROR: not a directory";

        boolean recursive = args.path("recursive").asBoolean(false);
        int maxDepth = Math.min(10, Math.max(1, args.path("max_depth").asInt(3)));
        int maxEntries = Math.min(5000, Math.max(1, args.path("max_entries").asInt(500)));

        int[] count = {0};
        StringBuilder sb = new StringBuilder();

        try (Stream<Path> s = recursive ? Files.walk(root, maxDepth) : Files.list(root)) {
            s.sorted().forEach(p -> {
                if (count[0] >= maxEntries) return;
                if (p.equals(root)) return;
                String rel = root.relativize(p).toString();
                String type = Files.isDirectory(p) ? "d" : "f";
                long size = 0;
                if (type.equals("f")) { try { size = Files.size(p); } catch (Exception ignored) {} }
                sb.append(type).append(' ')
                        .append(String.format("%9d", size)).append(' ')
                        .append(rel).append('\n');
                count[0]++;
            });
        } catch (Exception e) {
            return "ERROR: " + e.getMessage();
        }
        if (count[0] >= maxEntries) sb.append("... (truncated at ").append(maxEntries).append(")\n");
        return sb.toString();
    }
}