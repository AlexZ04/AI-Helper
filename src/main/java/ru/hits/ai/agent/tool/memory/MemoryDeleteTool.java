package ru.hits.ai.agent.tool.memory;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.enums.MemoryStatus;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.memory.LongTermMemoryService;
import tools.jackson.databind.JsonNode;

import java.util.Map;
import java.util.UUID;

/**
 * Удаляет выбранную запись из долговременной памяти.
 */
@Component
@RequiredArgsConstructor
public class MemoryDeleteTool implements Tool {

    private final LongTermMemoryService memory;
    private final MemoryToolSupportService support;

    @Override
    public String getName() {
        return "memory_delete";
    }

    @Override
    public String getDescription() {
        return "Удаляет существующую запись памяти только по явной просьбе пользователя. Если запись нельзя определить однозначно, задай уточняющий вопрос. "
                + "Перед удалением прочитай запись в текущем запросе через memory_get, memory_search или memory_list. "
                + "ID_NOT_VERIFIED требует чтения записи, а не повторного согласия пользователя.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return support.objectSchema(Map.of(
                "id", support.field("string", "UUID существующей записи, полученный при поиске в памяти.")
        ), "id");
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        UUID id = support.readId(arguments);
        if (id == null) {
            return support.respond(MemoryStatus.INVALID_ARGUMENTS);
        }
        if (!context.hasVerifiedMemory(id)) {
            return support.respond(MemoryStatus.ID_NOT_VERIFIED);
        }
        return support.respond(context, memory.delete(id), null);
    }
}
