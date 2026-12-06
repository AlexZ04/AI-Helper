package ru.hits.ai.application.service.tool;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.enums.ReefMarketplace;
import ru.hits.ai.application.models.litellm.ChatToolCall;
import ru.hits.ai.application.models.litellm.ChatToolDefinition;
import ru.hits.ai.application.models.litellm.ChatToolFunctionCall;
import ru.hits.ai.application.models.litellm.ChatToolFunctionDefinition;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Проверяет вызовы инструментов от модели и передаёт их локальным или MCP-инструментам.
 */
@Service
@RequiredArgsConstructor
public class ToolExecutorService {

    private static final String FUNCTION_TYPE = "function";

    private final List<Tool> tools;
    private final ObjectMapper objectMapper;
    private final AgentInstructionsService agentInstructionsService;

    private volatile List<Tool> mcpTools = List.of();
    private volatile Map<String, Tool> toolsByName;
    @Getter
    private volatile List<ChatToolDefinition> toolDefinitions;

    @PostConstruct
    void initialize() {
        rebuild();
    }

    public synchronized void refresh(List<Tool> dynamicTools) {
        mcpTools = List.copyOf(dynamicTools);
        rebuild();
    }

    private void rebuild() {
        Map<String, Tool> byName = new LinkedHashMap<>();
        List<ChatToolDefinition> definitions = new ArrayList<>();
        for (Tool tool : tools) {
            byName.putIfAbsent(tool.getName(), tool);
        }
        for (Tool tool : mcpTools) {
            byName.putIfAbsent(tool.getName(), tool);
        }
        byName.values().forEach(tool -> definitions.add(new ChatToolDefinition(FUNCTION_TYPE,
                new ChatToolFunctionDefinition(tool.getName(), tool.getDescription(), tool.getParameters()))));
        toolsByName = Map.copyOf(byName);
        toolDefinitions = List.copyOf(definitions);
    }

    public String executeTool(ChatToolCall toolCall, ToolExecutionContext context) {
        if (context.getFinalAnswer() != null) {
            return "Вызов отменён: запрос уже завершён предыдущим инструментом.";
        }
        ChatToolFunctionCall function = toolCall.getFunction();
        if (!FUNCTION_TYPE.equals(toolCall.getType()) || function == null || !StringUtils.hasText(function.getName())) {
            return "Некорректный вызов инструмента.";
        }

        Tool tool = toolsByName.get(function.getName());
        if (tool == null) {
            return "Инструмент недоступен.";
        }
        if (tool.getName().startsWith("personal_calendar_")) {
            context.markPrivateTurn();
        }
        if (context.isPrivateTurn() && ("memory_save".equals(tool.getName()) || "memory_update".equals(tool.getName()))) {
            return "Данные личного сервиса нельзя переносить в общую долговременную память.";
        }

        JsonNode arguments;
        try {
            arguments = objectMapper.readTree(function.getArguments() == null ? "" : function.getArguments());
        } catch (JacksonException failure) {
            return "Аргументы инструмента должны быть объектом JSON.";
        }

        if (arguments == null || !arguments.isObject()) {
            return "Аргументы инструмента должны быть объектом JSON.";
        }

        context.reportProgress(tool.getName().startsWith("mcp_") ? "Вызываю MCP-инструмент"
                : progressMessage(tool.getName(), arguments));
        return agentInstructionsService.checkBeforeToolExecution(tool.getName(), arguments, context)
                .orElseGet(() -> tool.execute(arguments, context));
    }

    private String progressMessage(String name, JsonNode arguments) {
        return switch (name) {
            case "personal_calendar_status" -> "Проверяю подключение календаря";
            case "personal_calendar_connect" -> "Создаю ссылку подключения календаря";
            case "personal_calendar_events" -> "Читаю личный календарь";
            case "personal_calendar_create_event" -> "Создаю событие в календаре";
            case "image_generate" -> "Создаю изображение";
            case "speech_generate" -> "Создаю голосовое сообщение";
            case "video_generate" -> "Запускаю генерацию видео";
            case "video_status" -> "Проверяю генерацию видео";
            case "web_search" -> "Ищу информацию в интернете";
            case "marketplace_api_search" -> ReefMarketplace.findByEngine(arguments.path("marketplace").asString(""))
                    .map(marketplace -> "Ищу товары " + marketplace.getSearchLocation())
                    .orElse("Ищу товары на маркетплейсах");
            case "marketplace_product_details" -> "Проверяю карточку товара";
            case "github_repos", "github_issues", "github_pull_requests", "github_commits", "github_contents" -> "Запрашиваю GitHub";
            case "web_fetch", "web_open" -> "Читаю веб-страницу";
            case "shell_exec" -> "Выполняю команду в песочнице";
            case "read_file", "list_dir", "stat", "read_agent_instructions" -> "Читаю файлы проекта";
            case "write_file", "delete_path" -> "Работаю с файлами в песочнице";
            default -> "Выполняю инструмент";
        };
    }
}
