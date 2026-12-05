package ru.hits.ai.agent.tool.os;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Позволяет агенту выполнять shell-команды в изолированной песочнице.
 */
@Component
@RequiredArgsConstructor
public class ShellExecTool implements Tool {

    private final ShellRunner shellRunner;

    @Override
    public String getName() { return "shell_exec"; }

    @Override
    public String getDescription() {
        return "Выполняет команду Bash или PowerShell 7 в изолированной Linux-песочнице без доступа к сети. "
                + "Возвращает код завершения, stdout и stderr.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "command", Map.of(
                                "type", "string",
                                "description", "Команда выбранной оболочки, например ls -la для Bash или Get-ChildItem для PowerShell."
                        ),
                        "shell", Map.of(
                                "type", "string",
                                "enum", List.of("bash", "pwsh"),
                                "default", "bash",
                                "description", "Оболочка для выполнения команды. Выберите pwsh для PowerShell 7."
                        ),
                        "cwd", Map.of(
                                "type", "string",
                                "default", ".",
                                "description", "Рабочий каталог относительно /workspace."
                        ),
                        "timeout_sec", Map.of(
                                "type", "integer",
                                "default", ShellRunner.DEFAULT_TIMEOUT_SEC,
                                "minimum", 1, "maximum", 120
                        ),
                        "env", Map.of(
                                "type", "object",
                                "description", "Необязательные переменные окружения."
                        )
                ),
                "required", List.of("command")
        );
    }

    @Override
    public String execute(JsonNode args, ToolExecutionContext ctx) {
        String command = args.path("command").asString("");
        if (command == null || command.isBlank())
            return "ERROR: empty command";

        JsonNode shellArgument = args.path("shell");
        String shell = shellArgument.isMissingNode() ? "bash" : shellArgument.asString("");
        if (!"bash".equals(shell) && !"pwsh".equals(shell))
            return "ERROR: unsupported shell: expected bash or pwsh";

        String cwd = args.path("cwd").asString(".");
        long timeout = Math.min(120, Math.max(1, args.path("timeout_sec").asLong(ShellRunner.DEFAULT_TIMEOUT_SEC)));

        Map<String,String> env = new LinkedHashMap<>();
        if (args.has("env") && args.get("env").isObject()) {
            args.get("env").properties().forEach(en -> {
                if (en.getKey().matches("[A-Za-z_][A-Za-z0-9_]*") && en.getValue().isString())
                    env.put(en.getKey(), en.getValue().asString());
            });
        }

        try {
            var r = shellRunner.run(command, shell, cwd, env, timeout);
            StringBuilder sb = new StringBuilder();
            sb.append("exit_code: ").append(r.exitCode()).append('\n');
            sb.append("duration_ms: ").append(r.durationMs()).append('\n');
            if (r.truncated()) sb.append("truncated: true\n");
            sb.append("--- stdout ---\n").append(r.stdout());
            if (!r.stdout().endsWith("\n") && !r.stdout().isEmpty()) sb.append('\n');
            sb.append("--- stderr ---\n").append(r.stderr());
            return sb.toString();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "ERROR: command interrupted";
        } catch (IOException e) {
            return "ERROR: " + e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }
}