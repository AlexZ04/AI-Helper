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
import ru.hits.ai.application.service.agent.AgentOutputService;
import ru.hits.ai.client.telegram.settings.TelegramMessages;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
public class Agent {

    private static final String LENGTH_FINISH_REASON = "length";

    private final ToolExecutorService toolExecutorService;
    private final ContextService contextService;
    private final SessionHistoryService sessionHistoryService;
    private final ApplicationEventPublisher eventPublisher;
    private final AgentOutputService outputService;

    @Value("${ai-helper.agent.retry-final-answer-prompt}")
    private String retryFinalAnswerPrompt;

    @Value("${ai-helper.agent.continue-answer-prompt}")
    private String continueAnswerPrompt;

    @Value("${ai-helper.agent.max-tool-rounds}")
    private int maxToolRounds;

    @Value("${ai-helper.agent.max-answer-continuations}")
    private int maxAnswerContinuations;

    @Transactional
    public AgentResponse respondWithNotifications(UUID sessionId, String message, SessionPlatform platform, String platformUserId) {
        return respondWithNotifications(sessionId, AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(), message),
                platform, platformUserId, status -> {});
    }

    @Transactional
    public AgentResponse respondWithNotifications(UUID sessionId, ChatMessageRequest message, SessionPlatform platform,
                                                  String platformUserId, Consumer<String> progressListener) {
        if (message == null || message.isEmpty()) {
            return new AgentResponse(Optional.empty(), List.of());
        }

        ToolExecutionContext toolContext = new ToolExecutionContext(sessionId, platform, platformUserId);
        toolContext.setProgressListener(progressListener);
        toolContext.reportProgress("Подготавливаю контекст");
        SessionContext context = contextService.createContext(toolContext, message);
        List<ChatToolDefinition> tools = toolExecutorService.getToolDefinitions();
        List<ChatMessageRequest> generatedMessages = outputService.prepareMessages(processRequest(context, tools), toolContext);

        List<ChatMessageRequest> newMessages = new ArrayList<>();
        newMessages.add(context.getUserMessage());
        newMessages.addAll(generatedMessages);
        long lastSequenceNumber = context.getHistory()
                .getLastSequenceNumber();
        sessionHistoryService.appendMessages(sessionId, context.getHistory().getModelAlias(), lastSequenceNumber, newMessages);
        contextService.checkAfterTurn(context, generatedMessages, tools);

        if (lastSequenceNumber == 0) {
            eventPublisher.publishEvent(new FirstSessionMessageSaved(sessionId, message.getContent()));
        }

        Optional<String> answer = Optional.of(newMessages.getLast())
                .filter(reply -> MessageRole.ASSISTANT.toApiValue()
                        .equals(reply.getRole()))
                .map(ChatMessageRequest::getContent)
                .filter(StringUtils::hasText);
        List<String> notifications = new ArrayList<>();

        if (toolContext.isModelPaymentRequired()) {
            if (answer.isPresent()) {
                notifications.add(TelegramMessages.MODEL_PAYMENT_REQUIRED);
            } else {
                answer = Optional.of(TelegramMessages.MODEL_PAYMENT_REQUIRED);
            }
        }

        if (toolContext.isMemoryChanged()) {
            notifications.add(TelegramMessages.MEMORY_UPDATED_NOTICE);
        }
        toolContext.getActiveSkills().keySet().forEach(name ->
                notifications.add(TelegramMessages.SKILL_LOADED_NOTICE.formatted(name)));
        return new AgentResponse(answer, List.copyOf(notifications), toolContext.getGeneratedImages(), toolContext.getGeneratedSpeech());
    }

    private List<ChatMessageRequest> processRequest(SessionContext context, List<ChatToolDefinition> tools) {
        List<ChatMessageRequest> messages = new ArrayList<>();

        for (int round = 0; round <= maxToolRounds; round++) {
            boolean toolCallsAllowed = round < maxToolRounds;
            ChatMessageResponse response = contextService.request(context, messages, tools, toolCallsAllowed)
                    .orElse(null);

            if (response == null) {
                break;
            }

            List<ChatToolCall> toolCalls = response.getToolCalls();
            if (!toolCallsAllowed || toolCalls == null || toolCalls.isEmpty()
                    || toolCalls.stream().anyMatch(call -> call == null || !StringUtils.hasText(call.getId()))) {
                resolveFinalAnswer(context, messages, tools, response).ifPresent(messages::add);
                break;
            }

            messages.add(AgentMessageUtils.createAssistantMessage(response));
            for (ChatToolCall toolCall : toolCalls) {
                ChatMessageRequest toolResult = AgentMessageUtils.createMessage(MessageRole.TOOL.toApiValue(), toolExecutorService.executeTool(toolCall, context.getToolContext()));
                toolResult.setToolCallId(toolCall.getId());
                messages.add(toolResult);
            }
            context.getToolContext().finishToolRound();
            String finalAnswer = context.getToolContext().getFinalAnswer();
            if (finalAnswer != null) {
                messages.add(AgentMessageUtils.createMessage(MessageRole.ASSISTANT.toApiValue(), finalAnswer));
                break;
            }
        }

        return List.copyOf(messages);
    }

    private Optional<ChatMessageRequest> resolveFinalAnswer(SessionContext context, List<ChatMessageRequest> messages,
                                                 List<ChatToolDefinition> tools, ChatMessageResponse response) {
        if (!StringUtils.hasText(response.getContent())) {
            List<ChatMessageRequest> retry = new ArrayList<>(messages);
            retry.add(AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(), retryFinalAnswerPrompt));
            response = contextService.request(context, retry, tools, false)
                    .orElse(null);
        }

        if (response == null || !StringUtils.hasText(response.getContent())) {
            return context.getToolContext().isModelPaymentRequired()
                    ? Optional.empty() : Optional.of(unavailableFinalAnswer(messages));
        }
        if (response.getToolCalls() != null && !response.getToolCalls().isEmpty()) {
            return Optional.of(AgentMessageUtils.createMessage(MessageRole.ASSISTANT.toApiValue(), response.getContent()));
        }
        return Optional.of(finishAnswer(context, messages, tools, response));
    }

    private ChatMessageRequest unavailableFinalAnswer(List<ChatMessageRequest> messages) {
        String text = messages.isEmpty()
                ? TelegramMessages.AGENT_EMPTY_ANSWER : TelegramMessages.AGENT_FINAL_ANSWER_UNAVAILABLE;
        return AgentMessageUtils.createMessage(MessageRole.ASSISTANT.toApiValue(), text);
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
            continuation.add(AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(), continueAnswerPrompt));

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
