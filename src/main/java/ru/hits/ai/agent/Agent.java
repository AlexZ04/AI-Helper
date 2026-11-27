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

    private static final String LENGTH_FINISH_REASON = "length";
    private static final String CONTINUE_ANSWER = """
            Продолжи предыдущий ответ с места обрыва, начиная с нового предложения или пункта.
            Выдай оставшуюся часть сейчас. Не повторяй уже перечисленное и не проси подтверждения для продолжения.
            Опирайся на уже полученные результаты инструментов и явно сообщи, если данных для полной выдачи недостаточно.
            """;

    private final ToolExecutorService toolExecutorService;
    private final ContextService contextService;
    private final SessionHistoryService sessionHistoryService;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${ai-helper.agent.max-tool-rounds}")
    private int maxToolRounds;

    @Value("${ai-helper.agent.max-answer-continuations}")
    private int maxAnswerContinuations;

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
                ChatMessageRequest answer = finishAnswer(context, messages, tools, response);
                if (StringUtils.hasText(answer.getContent())) {
                    messages.add(answer);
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

    private ChatMessageRequest finishAnswer(SessionContext context, List<ChatMessageRequest> toolMessages,
                                            List<ChatToolDefinition> tools, ChatMessageResponse firstResponse) {
        ChatMessageRequest answer = AgentMessageUtils.createAssistantMessage(firstResponse);
        String finishReason = firstResponse.getFinishReason();

        for (int attempt = 0; attempt < maxAnswerContinuations && LENGTH_FINISH_REASON.equals(finishReason); attempt++) {
            String prefix = continuationPrefix(answer.getContent());
            List<ChatMessageRequest> continuation = new ArrayList<>(toolMessages);
            if (StringUtils.hasText(prefix)) {
                ChatMessageRequest draft = AgentMessageUtils.createAssistantMessage(firstResponse);
                draft.setContent(prefix);
                continuation.add(draft);
            }
            continuation.add(AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(), CONTINUE_ANSWER));

            ChatMessageResponse response = contextService.request(context, continuation, tools, false).orElse(null);
            if (response == null || !StringUtils.hasText(response.getContent())
                    || (response.getToolCalls() != null && !response.getToolCalls().isEmpty())) {
                break;
            }

            String nextText = response.getContent().stripLeading();
            if (!StringUtils.hasText(prefix)) {
                answer.setContent(nextText);
            } else {
                answer.setContent(prefix.stripTrailing() + "\n" + nextText);
            }
            finishReason = response.getFinishReason();
        }

        if (LENGTH_FINISH_REASON.equals(finishReason) && StringUtils.hasText(answer.getContent())) {
            answer.setContent(answer.getContent() + "\n\n" + TelegramMessages.AGENT_ANSWER_INCOMPLETE);
        }

        return answer;
    }

    private String continuationPrefix(String text) {
        if (!StringUtils.hasText(text)) {
            return "";
        }
        String draft = text.stripTrailing();
        int lastLineStart = draft.lastIndexOf('\n');
        return lastLineStart > 0 ? draft.substring(0, lastLineStart) : draft;
    }
}
