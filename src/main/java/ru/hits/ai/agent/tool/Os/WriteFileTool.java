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
public class WriteFileTool implements Tool {
    private static final long MAX_WRITE_BYTES = 1024 * 1024; // 1 MB

    @Override public String getName() { return "write_file"; }

    @Override public String getDescription() {
        return "Creates or overwrites a UTF-8 text file in /workspace. Content is limited to 1 MiB.";
    }

    @Override public Map<String, Object> getParameters() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "path", Map.of("type", "string",
                                "description", "Path relative to /workspace."),
                        "content", Map.of("type", "string",
                                "description", "UTF-8 text to write."),
                        "overwrite", Map.of("type", "boolean", "default", false),
                        "create_dirs", Map.of("type", "boolean", "default", true)
                ),
                "required", List.of("path", "content")
        );
    }

    @Override public String execute(JsonNode args, ToolExecutionContext ctx) {
        Path target;
        try { target = ShellRunner.safeResolve(args.get("path").asText()); }
        catch (Exception e) { return "ERROR: " + e.getMessage(); }

        if (target.equals(ShellRunner.WORKSPACE))
            return "ERROR: path must point to a file";
        if (Files.isDirectory(target))
            return "ERROR: path is a directory";

        String content = args.get("content").asText();
        if (content.getBytes(StandardCharsets.UTF_8).length > MAX_WRITE_BYTES)
            return "ERROR: content exceeds " + MAX_WRITE_BYTES + " bytes";

        boolean overwrite = args.path("overwrite").asBoolean(false);
        boolean createDirs = args.path("create_dirs").asBoolean(true);

        try {
            if (createDirs && target.getParent() != null)
                Files.createDirectories(target.getParent());
            if (Files.exists(target) && !overwrite)
                return "ERROR: file exists (overwrite=true to replace)";

            Path tmp = Files.createTempFile(
                    target.getParent() != null ? target.getParent() : ShellRunner.WORKSPACE,
                    ".wf-", ".tmp");
            Files.writeString(tmp, content, StandardCharsets.UTF_8);
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
            return "OK: wrote " + content.getBytes(StandardCharsets.UTF_8).length
                    + " bytes to " + args.get("path").asText();
        } catch (Exception e) {
            return "ERROR: " + e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }
}