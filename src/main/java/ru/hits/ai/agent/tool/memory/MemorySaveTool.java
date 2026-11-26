package ru.hits.ai.agent.tool.memory;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.enums.MemoryStatus;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.memory.LongTermMemoryService;
import tools.jackson.databind.JsonNode;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class MemorySaveTool implements Tool {

    private final LongTermMemoryService memory;
    private final MemoryToolSupportService support;

    @Override
    public String getName() {
        return "memory_save";
    }

    @Override
    public String getDescription() {
        return "Save a confirmed long-term fact. Search for related memories first. If the save reports POSSIBLE_CONFLICT, update a superseded fact, or explicitly allow a related but distinct fact.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return support.objectSchema(Map.of(
                "content", support.field("string", "One confirmed long-term fact in the user's language."),
                "allow_related", support.field("boolean", "Allow a distinct fact after reviewing possible conflicts.")
        ), "content");
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        String content = support.readText(arguments, "content");
        JsonNode allowRelated = arguments.path("allow_related");
        if (!allowRelated.isMissingNode() && !allowRelated.isBoolean()) {
            return support.respond(MemoryStatus.INVALID_ARGUMENTS);
        }

        String reviewedContent = content == null ? null : content.strip();
        boolean relatedWasReviewed = allowRelated.asBoolean(false) && context.hasReviewedRelatedMemory(reviewedContent);
        return support.respond(context, memory.save(context.getSessionId(), content, relatedWasReviewed), reviewedContent);
    }
}
