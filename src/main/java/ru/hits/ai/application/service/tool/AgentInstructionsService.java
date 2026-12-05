package ru.hits.ai.application.service.tool;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.agent.tool.os.ShellRunner;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;

/**
 * Загружает действующие для пути правила из {@code AGENTS.md} и учитывает их перед файловыми операциями.
 */
@Service
@RequiredArgsConstructor
public class AgentInstructionsService {

    public static final String INSTRUCTIONS_HEADER = "Правила проекта из AGENTS.md";

    private final ShellRunner shellRunner;
    private final ObjectMapper objectMapper;

    public String readInstructions(String path, ToolExecutionContext context) {
        try {
            JsonNode scope = loadInstructions(path);
            JsonNode instructions = scope.path("instructions");
            if (instructions.isEmpty()) {
                return "Для каталога «" + scope.path("directory").asString() + "» файлы AGENTS.md не найдены.";
            }
            context.registerProjectInstructions(instructions.toString());
            return formatInstructions(scope);
        } catch (IOException failure) {
            return failure.getMessage();
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            return "Чтение AGENTS.md прервано.";
        }
    }

    public Optional<String> checkBeforeToolExecution(String toolName, JsonNode arguments, ToolExecutionContext context) {
        String path = switch (toolName) {
            case "write_file", "delete_path" -> arguments.path("path").asString("");
            case "shell_exec" -> arguments.path("cwd").asString(".").isEmpty()
                    ? "." : arguments.path("cwd").asString(".");
            default -> "";
        };
        if (path.isEmpty()) {
            return Optional.empty();
        }

        try {
            JsonNode scope = loadInstructions(path);
            JsonNode instructions = scope.path("instructions");
            if (instructions.isEmpty() || context.hasReviewedProjectInstructions(instructions.toString())) {
                return Optional.empty();
            }
            context.registerProjectInstructions(instructions.toString());
            return Optional.of(formatInstructions(scope)
                    + "\n\nОперация ещё не выполнена. Учти правила и вызови нужный инструмент снова.");
        } catch (IOException failure) {
            return Optional.of(failure.getMessage() + " Операция остановлена.");
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            return Optional.of("Чтение AGENTS.md прервано. Операция остановлена.");
        }
    }

    private JsonNode loadInstructions(String path) throws IOException, InterruptedException {
        var result = shellRunner.runOp(Map.of("op", "project_instructions", "path", path));
        if (result.exitCode() != 0 || result.truncated()) {
            throw new IOException("Не удалось проверить AGENTS.md в песочнице."
                    + (result.stderr().isBlank() ? "" : " " + result.stderr().strip()));
        }
        JsonNode scope;
        try {
            scope = objectMapper.readTree(result.stdout());
        } catch (JacksonException failure) {
            throw new IOException("Песочница вернула некорректный ответ при чтении AGENTS.md.");
        }
        if (scope == null || !scope.path("directory").isString() || !scope.path("instructions").isArray()) {
            throw new IOException("Песочница вернула некорректный ответ при чтении AGENTS.md.");
        }
        return scope;
    }

    private String formatInstructions(JsonNode scope) {
        return INSTRUCTIONS_HEADER + " для каталога «" + scope.path("directory").asString() + "»\n"
                + scope.path("instructions");
    }
}
