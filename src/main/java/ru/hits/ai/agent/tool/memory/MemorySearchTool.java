package ru.hits.ai.agent.tool.memory;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.memory.LongTermMemoryService;
import tools.jackson.databind.JsonNode;

import java.util.Map;

/**
 * Ищет факты в долговременной памяти по смыслу запроса.
 */
@Component
@RequiredArgsConstructor
public class MemorySearchTool implements Tool {

    private final LongTermMemoryService memory;
    private final MemoryToolSupportService support;

    @Override
    public String getName() {
        return "memory_search";
    }

    @Override
    public String getDescription() {
        return "Ищет по смыслу подходящие записи долговременной памяти из разных сессий. Возвращает идентификаторы, содержимое и оценки сходства.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return support.objectSchema(Map.of(
                "query", support.field("string", "Описание искомой информации на естественном языке."),
                "limit", support.field("integer", "Максимальное число совпадений.")
        ), "query");
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        return support.respond(context, memory.search(support.readText(arguments, "query"),
                support.readInteger(arguments, "limit")), null);
    }
}
