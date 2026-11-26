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
public class MemoryListTool implements Tool {

    private final LongTermMemoryService memory;
    private final MemoryToolSupportService support;

    @Override
    public String getName() {
        return "memory_list";
    }

    @Override
    public String getDescription() {
        return "List long-term memories by most recently updated, using zero-based pages. Use hasMore to decide whether to request the next page.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return support.objectSchema(Map.of(
                "page", support.field("integer", "Zero-based page number, defaults to 0."),
                "limit", support.field("integer", "Maximum number of memories per page.")
        ));
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        Integer page = support.readInteger(arguments, "page");
        return support.respond(context, memory.list(page == null ? 0 : page, support.readInteger(arguments, "limit")), null);
    }
}
