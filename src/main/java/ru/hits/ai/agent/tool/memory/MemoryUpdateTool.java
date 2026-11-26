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
public class MemoryUpdateTool implements Tool {

    private final LongTermMemoryService memory;
    private final MemoryToolSupportService support;

    @Override
    public String getName() {
        return "memory_update";
    }

    @Override
    public String getDescription() {
        return "Replace the content of an outdated memory. Use a UUID returned by a memory lookup in the current user turn.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return support.objectSchema(Map.of(
                "id", support.field("string", "Existing memory UUID obtained from a memory lookup."),
                "content", support.field("string", "Complete updated fact, using confirmed information.")
        ), "id", "content");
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
        return support.respond(context, memory.update(context.getSessionId(), id, support.readText(arguments, "content")), null);
    }
}
