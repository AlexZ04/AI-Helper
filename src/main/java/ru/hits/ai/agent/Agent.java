package ru.hits.ai.agent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
import ru.hits.ai.application.service.agent.AgentOutputService;
import ru.hits.ai.application.service.calendar.PersonalCalendarDialogService;
import ru.hits.ai.application.service.session.ContextService;
import ru.hits.ai.application.service.session.SessionHistoryService;
import ru.hits.ai.application.service.tool.ToolExecutorService;
import ru.hits.ai.application.utils.AgentMessageUtils;
import ru.hits.ai.application.utils.MarketplaceAnswerFormat;
import ru.hits.ai.application.messages.AgentMessages;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Ведёт цикл диалога с моделью, выполняет вызовы инструментов и собирает ответ пользователю.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class Agent {

    private static final String LENGTH_FINISH_REASON = "length";
    private static final int MAX_PROGRESS_MESSAGE_LENGTH = 320;
    private static final Pattern PROMISE_TO_CONTINUE = Pattern.compile(
            "(?iu)(?:^|[.!?]\\s+)(?:(?:сейчас|теперь|затем|сначала|дальше)\\s+)?"
                    + "(?:проверю|поищу|посмотрю|открою|уточню|сверю|изучу|соберу|сравню)\\s+[^.!?]+[.!?]?$");

    private final ToolExecutorService toolExecutorService;
    private final ContextService contextService;
    private final SessionHistoryService sessionHistoryService;
    private final ApplicationEventPublisher eventPublisher;
    private final AgentOutputService outputService;
    private final PersonalCalendarDialogService personalCalendarDialogService;

    @Value("${ai-helper.agent.retry-final-answer-prompt}")
    private String retryFinalAnswerPrompt;

    @Value("${ai-helper.agent.resume-tool-work-prompt}")
    private String resumeToolWorkPrompt;

    @Value("${ai-helper.agent.repair-marketplace-answer-prompt}")
    private String repairMarketplaceAnswerPrompt;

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
        personalCalendarDialogService.save(toolContext, newMessages);
        long lastSequenceNumber = context.getHistory()
                .getLastSequenceNumber();
        sessionHistoryService.appendMessages(sessionId, context.getHistory().getModelAlias(), lastSequenceNumber, newMessages, toolContext.isPrivateTurn());
        contextService.checkAfterTurn(context, generatedMessages, tools);

        if (lastSequenceNumber == 0) {
            eventPublisher.publishEvent(new FirstSessionMessageSaved(sessionId,
                    toolContext.isPrivateTurn() ? "Запрос к личному сервису" : message.getContent()));
        }

        Optional<String> answer = Optional.of(newMessages.getLast())
                .filter(reply -> MessageRole.ASSISTANT.toApiValue()
                        .equals(reply.getRole()))
                .map(ChatMessageRequest::getContent)
                .filter(StringUtils::hasText);
        List<String> notifications = new ArrayList<>();

        if (toolContext.isModelPaymentRequired()) {
            if (answer.isPresent()) {
                notifications.add(AgentMessages.MODEL_PAYMENT_REQUIRED);
            } else {
                answer = Optional.of(AgentMessages.MODEL_PAYMENT_REQUIRED);
            }
        }

        if (toolContext.isMemoryChanged()) {
            notifications.add(AgentMessages.MEMORY_UPDATED_NOTICE);
        }
        toolContext.getActiveSkills().keySet().forEach(name ->
                notifications.add(AgentMessages.SKILL_LOADED_NOTICE.formatted(name)));
        notifications.addAll(toolContext.getNotifications());
        return new AgentResponse(answer, List.copyOf(notifications), toolContext.getGeneratedImages(),
                toolContext.getGeneratedSpeech(), toolContext.getPendingCalendarSubscription());
    }

    private List<ChatMessageRequest> processRequest(SessionContext context, List<ChatToolDefinition> tools) {
        List<ChatMessageRequest> messages = new ArrayList<>();
        boolean progressRetryUsed = false;

        for (int round = 0; round <= maxToolRounds; round++) {
            boolean toolCallsAllowed = round < maxToolRounds;
            List<ChatMessageRequest> requestMessages = messages;
            if (!toolCallsAllowed && !messages.isEmpty()) {
                log.info("Достигнут лимит раундов инструментов: rounds={}", round);
                requestMessages = appendPrompt(messages, retryFinalAnswerPrompt);
            }
            ChatMessageResponse response = contextService.request(context, requestMessages, tools, toolCallsAllowed)
                    .orElse(null);

            if (toolCallsAllowed && !progressRetryUsed && !messages.isEmpty() && isProgressMessage(response)) {
                progressRetryUsed = true;
                log.info("Модель остановилась на промежуточном сообщении: round={}, finishReason={}",
                        round, response.getFinishReason());
                response = contextService.request(context, appendPrompt(messages, resumeToolWorkPrompt), tools, true)
                        .orElse(response);
            }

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
        if (!hasFinalText(response, messages)) {
            log.info("Запрашиваю итоговый текст: finishReason={}, hasText={}, toolResults={}",
                    response.getFinishReason(), StringUtils.hasText(response.getContent()),
                    messages.stream().filter(message -> MessageRole.TOOL.toApiValue().equals(message.getRole())).count());
            response = contextService.request(context, appendPrompt(messages, retryFinalAnswerPrompt), tools, false)
                    .orElse(null);
        }

        if (!hasFinalText(response, messages)) {
            return context.getToolContext().isModelPaymentRequired()
                    ? Optional.empty() : Optional.of(unavailableFinalAnswer(messages));
        }
        ChatMessageRequest answer = response.getToolCalls() != null && !response.getToolCalls().isEmpty()
                ? AgentMessageUtils.createMessage(MessageRole.ASSISTANT.toApiValue(), response.getContent())
                : finishAnswer(context, messages, tools, response);
        return Optional.of(checkMarketplaceAnswer(context, messages, tools, answer));
    }

    private ChatMessageRequest checkMarketplaceAnswer(SessionContext context, List<ChatMessageRequest> messages,
                                                       List<ChatToolDefinition> tools, ChatMessageRequest answer) {
        if (!MarketplaceAnswerFormat.appliesTo(context.getToolContext(), messages)
                || MarketplaceAnswerFormat.isComplete(answer.getContent())) {
            return answer;
        }

        log.info("Запрашиваю исправление формата подборки товаров");
        ChatMessageResponse rewritten = contextService.request(context,
                appendPrompt(messages, repairMarketplaceAnswerPrompt), tools, false).orElse(null);
        if (hasFinalText(rewritten, messages) && (rewritten.getToolCalls() == null || rewritten.getToolCalls().isEmpty())
                && MarketplaceAnswerFormat.isComplete(rewritten.getContent())) {
            return AgentMessageUtils.createAssistantMessage(rewritten);
        }
        log.info("Формат подборки не удалось исправить, отправляю исходный ответ");
        return answer;
    }

    private List<ChatMessageRequest> appendPrompt(List<ChatMessageRequest> messages, String prompt) {
        List<ChatMessageRequest> request = new ArrayList<>(messages);
        request.add(AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(), prompt));
        return request;
    }

    private boolean hasFinalText(ChatMessageResponse response, List<ChatMessageRequest> messages) {
        return response != null && StringUtils.hasText(response.getContent())
                && (messages.isEmpty() || !isProgressMessage(response));
    }

    private boolean isProgressMessage(ChatMessageResponse response) {
        if (response == null || (response.getToolCalls() != null && !response.getToolCalls().isEmpty())
                || !StringUtils.hasText(response.getContent())) {
            return false;
        }
        String text = response.getContent().strip();
        return text.length() <= MAX_PROGRESS_MESSAGE_LENGTH && text.lines().count() == 1
                && PROMISE_TO_CONTINUE.matcher(text).find();
    }

    private ChatMessageRequest unavailableFinalAnswer(List<ChatMessageRequest> messages) {
        String text = messages.isEmpty()
                ? AgentMessages.AGENT_EMPTY_ANSWER : AgentMessages.AGENT_FINAL_ANSWER_UNAVAILABLE;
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
            answer.setContent(answer.getContent() + "\n\n" + AgentMessages.AGENT_ANSWER_INCOMPLETE);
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
