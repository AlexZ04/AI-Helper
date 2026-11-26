package ru.hits.ai.agent.tool.memory;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.memory.LongTermMemoryService;
import tools.jackson.databind.JsonNode;

import java.util.Map;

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
        return "Find relevant long-term memories across sessions using semantic search. Returns IDs, content and similarity scores.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return support.objectSchema(Map.of(
                "query", support.field("string", "Natural-language description of the information to find."),
                "limit", support.field("integer", "Maximum number of matches to return.")
        ), "query");
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        return support.respond(context, memory.search(support.readText(arguments, "query"),
                support.readInteger(arguments, "limit")), null);
    }
}
