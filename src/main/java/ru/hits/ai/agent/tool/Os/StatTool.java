package ru.hits.ai.agent.tool.os;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/**
 * Возвращает сведения о файле или каталоге в песочнице.
 */
@Component
@RequiredArgsConstructor
public class StatTool implements Tool {

    private final ShellRunner shellRunner;

    @Override
    public String getName() {
        return "stat";
    }

    @Override
    public String getDescription() {
        return "Возвращает тип, размер, время изменения и права доступа к файлу или каталогу.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of(
                "path", Map.of("type", "string", "description", "Путь относительно /workspace.")
        ), "required", List.of("path"));
    }

    @Override
    public String execute(JsonNode args, ToolExecutionContext ctx) {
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