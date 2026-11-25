package ru.hits.ai.agent;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.enums.MessageRole;
import ru.hits.ai.application.event.FirstSessionMessageSaved;
import ru.hits.ai.application.models.litellm.*;
import ru.hits.ai.application.models.session.SessionContext;
import ru.hits.ai.application.service.session.SessionHistoryService;
import ru.hits.ai.application.utils.AgentMessageUtils;
import ru.hits.ai.infrastructure.litellm.LiteLlmClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class Agent {

    private static final String FUNCTION_TYPE = "function";

    private final LiteLlmClient liteLlmClient;
    private final List<Tool> tools;
    private final ObjectMapper objectMapper;
    private final SessionHistoryService sessionHistoryService;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${ai-helper.agent.system-prompt}")
    private String systemPrompt;

    @Value("${ai-helper.agent.max-tool-rounds}")
    private int maxToolRounds;

    private Map<String, Tool> toolsByName;
    private List<ChatToolDefinition> toolDefinitions;

    @PostConstruct
    void initialize() {
        toolsByName = tools.stream()
                .collect(Collectors.toUnmodifiableMap(Tool::getName, Function.identity()));
        toolDefinitions = tools.stream()
                .map(tool -> new ChatToolDefinition(FUNCTION_TYPE,
                        new ChatToolFunctionDefinition(tool.getName(), tool.getDescription(), tool.getParameters())))
                .toList();
    }

    @Transactional
    public Optional<String> respond(UUID sessionId, String message) {
        if (!StringUtils.hasText(message)) {
            return Optional.empty();
        }

        SessionContext context = sessionHistoryService.loadHistoryForUpdate(sessionId);

        List<ChatMessageRequest> initialMessages = new ArrayList<>();
        initialMessages.add(AgentMessageUtils.createMessage(MessageRole.SYSTEM.toApiValue(), systemPrompt));
        initialMessages.addAll(context.getMessages());

        ChatMessageRequest userMessage = AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(), message);
        initialMessages.add(userMessage);

        List<ChatMessageRequest> generatedMessages = processTools(context.getModelAlias(), initialMessages);

        List<ChatMessageRequest> newMessages = new ArrayList<>();
        newMessages.add(userMessage);
        newMessages.addAll(generatedMessages);
        sessionHistoryService.appendMessages(sessionId, context, newMessages);

        if (context.getStoredMessageCount() == 0) {
            eventPublisher.publishEvent(new FirstSessionMessageSaved(sessionId, message));
        }

        return Optional.of(newMessages.getLast())
                .filter(reply -> MessageRole.ASSISTANT.toApiValue()
                        .equals(reply.getRole()))
                .map(ChatMessageRequest::getContent)
                .filter(StringUtils::hasText);
    }

    private List<ChatMessageRequest> processTools(String modelAlias, List<ChatMessageRequest> initialMessages) {
        List<ChatMessageRequest> messages = new ArrayList<>(initialMessages);

        for (int round = 0; round <= maxToolRounds; round++) {
            ChatMessageResponse response = liteLlmClient.request(modelAlias, messages, toolDefinitions)
                    .orElse(null);

            if (response == null) {
                break;
            }

            List<ChatToolCall> toolCalls = response.getToolCalls();
            if (toolCalls == null || toolCalls.isEmpty()) {
                if (StringUtils.hasText(response.getContent())) {
                    messages.add(AgentMessageUtils.createAssistantMessage(response));
                }
                break;
            }

            if (round == maxToolRounds || toolCalls.stream()
                    .anyMatch(call -> call == null || !StringUtils.hasText(call.getId()))) {
                break;
            }

            messages.add(AgentMessageUtils.createAssistantMessage(response));
            for (ChatToolCall toolCall : toolCalls) {
                ChatMessageRequest toolResult = AgentMessageUtils.createMessage(MessageRole.TOOL.toApiValue(), executeTool(toolCall));
                toolResult.setToolCallId(toolCall.getId());
                messages.add(toolResult);
            }
        }

        return List.copyOf(messages.subList(initialMessages.size(), messages.size()));
    }

    private String executeTool(ChatToolCall toolCall) {
        ChatToolFunctionCall function = toolCall.getFunction();
        if (!FUNCTION_TYPE.equals(toolCall.getType()) || function == null || !StringUtils.hasText(function.getName())) {
            return "Некорректный вызов инструмента.";
        }

        Tool tool = toolsByName.get(function.getName());
        if (tool == null) {
            return "Инструмент недоступен.";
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

        return tool.execute(arguments);
    }

}
