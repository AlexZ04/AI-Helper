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
        return "Delete an existing memory only when the user explicitly asks to remove it. Ask for clarification if the target is ambiguous. Look up the exact UUID first.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return support.objectSchema(Map.of(
                "id", support.field("string", "Existing memory UUID obtained from a memory lookup.")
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
