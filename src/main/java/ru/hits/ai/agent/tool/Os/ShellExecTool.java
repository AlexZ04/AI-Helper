package ru.hits.ai.agent.tool.Os;


import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;

import tools.jackson.databind.JsonNode;

import java.nio.file.Path;

import java.util.List;
import java.util.Map;

import java.util.*;
@Component
public class ShellExecTool implements Tool {
    @Override public String getName() { return "shell_exec"; }

    @Override public String getDescription() {
        return "Выполняет shell-команду в изолированной песочнице (/workspace, без сети). "
                + "Возвращает exit code, stdout, stderr. Команда запускается через bash -c.";
    }

    @Override public Map<String, Object> getParameters() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "command", Map.of(
                                "type", "string",
                                "description", "Shell-команда, например: 'ls -la && cat file.txt'"
                        ),
                        "cwd", Map.of(
                                "type", "string",
                                "default", ".",
                                "description", "Рабочая директория относительно /workspace"
                        ),
                        "timeout_sec", Map.of(
                                "type", "integer",
                                "default", 30,
                                "minimum", 1, "maximum", 120
                        ),
                        "env", Map.of(
                                "type", "object",
                                "description", "Дополнительные переменные окружения (необязательно)"
                        )
                ),
                "required", List.of("command")
        );
    }

    @Override public String execute(JsonNode args, ToolExecutionContext ctx) {
        String command = args.get("command").asText();
        if (command == null || command.isBlank())
            return "ERROR: empty command";

        Path cwd;
        try {
            cwd = ShellRunner.safeResolve(args.path("cwd").asText("."));
        } catch (IllegalArgumentException e) {
            return "ERROR: " + e.getMessage();
        }
        if (!java.nio.file.Files.isDirectory(cwd))
            return "ERROR: cwd is not a directory: " + cwd;

        long timeout = Math.min(120, Math.max(1, args.path("timeout_sec").asLong(30)));

        Map<String,String> env = new LinkedHashMap<>();
        if (args.has("env") && args.get("env").isObject()) {
            args.get("env").properties().forEach(en -> {
                if (en.getValue().isTextual()) env.put(en.getKey(), en.getValue().asText());
            });
        }

        try {
            var r = ShellRunner.run(List.of("bash", "-c", command), cwd, env, timeout);
            StringBuilder sb = new StringBuilder();
            sb.append("exit_code: ").append(r.exitCode()).append('\n');
            sb.append("duration_ms: ").append(r.durationMs()).append('\n');
            if (r.truncated()) sb.append("truncated: true\n");
            sb.append("--- stdout ---\n").append(r.stdout());
            if (!r.stdout().endsWith("\n") && !r.stdout().isEmpty()) sb.append('\n');
            sb.append("--- stderr ---\n").append(r.stderr());
            return sb.toString();
        } catch (Exception e) {
            return "ERROR: " + e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }
}