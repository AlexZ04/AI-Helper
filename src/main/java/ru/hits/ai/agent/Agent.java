package ru.hits.ai.agent;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import ru.hits.ai.application.enums.MessageRole;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.event.FirstSessionMessageSaved;
import ru.hits.ai.application.models.agent.AgentResponse;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.litellm.ChatMessageResponse;
import ru.hits.ai.application.models.litellm.ChatToolCall;
import ru.hits.ai.application.models.litellm.ChatToolDefinition;
import ru.hits.ai.application.models.session.SessionContext;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.session.ContextService;
import ru.hits.ai.application.service.session.SessionHistoryService;
import ru.hits.ai.application.service.tool.ToolExecutorService;
import ru.hits.ai.application.utils.AgentMessageUtils;
import ru.hits.ai.client.telegram.settings.TelegramMessages;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class Agent {

    private final ToolExecutorService toolExecutorService;
    private final ContextService contextService;
    private final SessionHistoryService sessionHistoryService;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${ai-helper.agent.max-tool-rounds}")
    private int maxToolRounds;

    @Transactional
    public AgentResponse respondWithNotifications(UUID sessionId, String message, SessionPlatform platform, String platformUserId) {
        if (!StringUtils.hasText(message)) {
            return new AgentResponse(Optional.empty(), List.of());
        }

        SessionContext context = contextService.createContext(sessionId, message);
        List<ChatToolDefinition> tools = toolExecutorService.getToolDefinitions();
        ToolExecutionContext toolContext = new ToolExecutionContext(sessionId, platform, platformUserId);
        List<ChatMessageRequest> generatedMessages = processRequest(context, tools, toolContext);

        List<ChatMessageRequest> newMessages = new ArrayList<>();
        newMessages.add(context.getUserMessage());
        newMessages.addAll(generatedMessages);
        long lastSequenceNumber = context.getHistory()
                .getLastSequenceNumber();
        sessionHistoryService.appendMessages(sessionId, context.getHistory().getModelAlias(), lastSequenceNumber, newMessages);
        contextService.checkAfterTurn(context, generatedMessages, tools);

        if (lastSequenceNumber == 0) {
            eventPublisher.publishEvent(new FirstSessionMessageSaved(sessionId, message));
        }

        Optional<String> answer = Optional.of(newMessages.getLast())
                .filter(reply -> MessageRole.ASSISTANT.toApiValue()
                        .equals(reply.getRole()))
                .map(ChatMessageRequest::getContent)
                .filter(StringUtils::hasText);
        List<String> notifications = toolContext.isMemoryChanged() ? List.of(TelegramMessages.MEMORY_UPDATED_NOTICE) : List.of();
        return new AgentResponse(answer, notifications);
    }

    private List<ChatMessageRequest> processRequest(SessionContext context, List<ChatToolDefinition> tools,
                                                    ToolExecutionContext toolContext) {
        List<ChatMessageRequest> messages = new ArrayList<>();

        for (int round = 0; round <= maxToolRounds; round++) {
            boolean toolCallsAllowed = round < maxToolRounds;
            ChatMessageResponse response = contextService.request(context, messages, tools, toolCallsAllowed)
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

            if (!toolCallsAllowed || toolCalls.stream().anyMatch(call -> call == null || !StringUtils.hasText(call.getId()))) {
                if (StringUtils.hasText(response.getContent())) {
                    messages.add(AgentMessageUtils.createMessage(MessageRole.ASSISTANT.toApiValue(), response.getContent()));
                }
                break;
            }

            messages.add(AgentMessageUtils.createAssistantMessage(response));
            for (ChatToolCall toolCall : toolCalls) {
                ChatMessageRequest toolResult = AgentMessageUtils.createMessage(MessageRole.TOOL.toApiValue(), toolExecutorService.executeTool(toolCall, toolContext));
                toolResult.setToolCallId(toolCall.getId());
                messages.add(toolResult);
            }
        }

        return List.copyOf(messages);
    }

}
