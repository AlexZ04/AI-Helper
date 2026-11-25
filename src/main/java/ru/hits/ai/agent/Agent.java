package ru.hits.ai.agent;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import ru.hits.ai.application.enums.MessageRole;
import ru.hits.ai.application.event.FirstSessionMessageSaved;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.litellm.ChatMessageResponse;
import ru.hits.ai.application.models.litellm.ChatToolCall;
import ru.hits.ai.application.models.session.SessionContext;
import ru.hits.ai.application.service.session.ContextService;
import ru.hits.ai.application.service.session.SessionHistoryService;
import ru.hits.ai.application.service.tool.ToolExecutorService;
import ru.hits.ai.application.utils.AgentMessageUtils;
import ru.hits.ai.infrastructure.litellm.LiteLlmClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class Agent {

    private final LiteLlmClient liteLlmClient;
    private final ToolExecutorService toolExecutorService;
    private final ContextService contextService;
    private final SessionHistoryService sessionHistoryService;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${ai-helper.agent.max-tool-rounds}")
    private int maxToolRounds;

    @Transactional
    public Optional<String> respond(UUID sessionId, String message) {
        if (!StringUtils.hasText(message)) {
            return Optional.empty();
        }

        SessionContext context = contextService.createContext(sessionId, message);
        List<ChatMessageRequest> generatedMessages = processRequest(context.getModelAlias(), context.getMessages());

        List<ChatMessageRequest> newMessages = new ArrayList<>();
        newMessages.add(context.getUserMessage());
        newMessages.addAll(generatedMessages);
        sessionHistoryService.appendMessages(sessionId, context.getModelAlias(), context.getStoredMessageCount(), newMessages);

        if (context.getStoredMessageCount() == 0) {
            eventPublisher.publishEvent(new FirstSessionMessageSaved(sessionId, message));
        }

        return Optional.of(newMessages.getLast())
                .filter(reply -> MessageRole.ASSISTANT.toApiValue()
                        .equals(reply.getRole()))
                .map(ChatMessageRequest::getContent)
                .filter(StringUtils::hasText);
    }

    private List<ChatMessageRequest> processRequest(String modelAlias, List<ChatMessageRequest> initialMessages) {
        List<ChatMessageRequest> messages = new ArrayList<>(initialMessages);

        for (int round = 0; round <= maxToolRounds; round++) {
            ChatMessageResponse response = liteLlmClient.request(modelAlias, messages, toolExecutorService.getToolDefinitions())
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
                ChatMessageRequest toolResult = AgentMessageUtils.createMessage(MessageRole.TOOL.toApiValue(), toolExecutorService.executeTool(toolCall));
                toolResult.setToolCallId(toolCall.getId());
                messages.add(toolResult);
            }
        }

        return List.copyOf(messages.subList(initialMessages.size(), messages.size()));
    }

}
