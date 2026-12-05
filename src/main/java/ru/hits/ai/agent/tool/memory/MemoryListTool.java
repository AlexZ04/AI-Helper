package ru.hits.ai.agent.tool.memory;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.memory.LongTermMemoryService;
import tools.jackson.databind.JsonNode;

import java.util.Map;

/**
 * Возвращает список записей долговременной памяти.
 */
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
        return "Показывает записи долговременной памяти, начиная с недавно обновлённых. Нумерация страниц начинается с 0. Проверяй hasMore, чтобы узнать, есть ли следующая страница.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return support.objectSchema(Map.of(
                "page", support.field("integer", "Номер страницы, начиная с 0. По умолчанию 0."),
                "limit", support.field("integer", "Максимальное число записей на странице.")
        ));
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        Integer page = support.readInteger(arguments, "page");
        return support.respond(context, memory.list(page == null ? 0 : page, support.readInteger(arguments, "limit")), null);
    }
}
