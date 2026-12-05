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
 * Читает запись долговременной памяти по идентификатору.
 */
@Component
@RequiredArgsConstructor
public class MemoryGetTool implements Tool {

    private final LongTermMemoryService memory;
    private final MemoryToolSupportService support;

    @Override
    public String getName() {
        return "memory_get";
    }

    @Override
    public String getDescription() {
        return "Читает актуальное содержимое записи памяти по известному UUID и проверяет ID в текущем запросе. "
                + "Если UUID известен из предыдущих сообщений, вызови перед memory_update или memory_delete. "
                + "При ID_NOT_VERIFIED прочитай запись этим инструментом и повтори операцию без нового подтверждения пользователя.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return support.objectSchema(Map.of("id", support.field("string", "UUID записи памяти из истории диалога или результатов инструментов.")), "id");
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        UUID id = support.readId(arguments);
        if (id == null) return support.respond(MemoryStatus.INVALID_ARGUMENTS);
        return support.respond(context, memory.get(id), null);
    }
}
