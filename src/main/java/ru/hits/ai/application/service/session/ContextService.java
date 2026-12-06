package ru.hits.ai.application.service.session;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AiModel;
import ru.hits.ai.application.event.SessionContextCheckRequested;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.litellm.ChatMessageResponse;
import ru.hits.ai.application.models.litellm.ChatToolDefinition;
import ru.hits.ai.application.models.session.FittedContext;
import ru.hits.ai.application.models.session.SessionContext;
import ru.hits.ai.application.models.session.SessionHistory;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.calendar.PersonalCalendarDialogService;
import ru.hits.ai.application.service.image.ImageContextService;
import ru.hits.ai.application.service.skill.SkillManagerService;
import ru.hits.ai.application.utils.ContextUtils;
import ru.hits.ai.client.litellm.LiteLlmClient;
import ru.hits.ai.domain.entity.session.ContextCompaction;
import ru.hits.ai.domain.entity.session.SessionMessage;
import ru.hits.ai.domain.repository.ContextCompactionRepository;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Собирает запрос к модели из инструкций, истории и нового сообщения с учётом лимита контекста.
 */
@Service
@RequiredArgsConstructor
public class ContextService {

    private static final String CONTEXT_LIMIT_MESSAGE =
            "Запрос слишком большой для выбранной модели. Сократите сообщение или начните новый диалог.";

    private final SessionHistoryService sessionHistoryService;
    private final ContextCompactionRepository compactionRepository;
    private final ContextCompactor compactor;
    private final ContextSettings settings;
    private final ContextTokenEstimator estimator;
    private final LiteLlmClient liteLlmClient;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final SkillManagerService skillManagerService;
    private final ImageContextService imageContextService;
    private final PersonalCalendarDialogService personalCalendarDialogService;

    @Value("${ai-helper.agent.system-prompt}")
    private String systemPrompt;

    @Value("${ai-helper.litellm.max-output-tokens}")
    private int maxOutputTokens;

    public SessionContext createContext(ToolExecutionContext toolContext, ChatMessageRequest message) {
        UUID sessionId = toolContext.getSessionId();
        SessionHistory history = sessionHistoryService.loadHistoryForUpdate(sessionId);
        history = imageContextService.prepareHistory(history, message);
        personalCalendarDialogService.restore(toolContext);
        return new SessionContext(sessionId, history, message, toolContext);
    }

    public Optional<ChatMessageResponse> request(SessionContext context, List<ChatMessageRequest> generatedTexts,
                                                 List<ChatToolDefinition> tools, boolean toolCallsAllowed) {
        List<ChatMessageRequest> currentTurn = ContextUtils.buildCurrentTurn(context.getUserMessage(), generatedTexts);
        if (!context.getToolContext().getPrivateMessages().isEmpty()) {
            var privateTurn = new ArrayList<>(context.getToolContext().getPrivateMessages());
            privateTurn.addAll(currentTurn);
            currentTurn = privateTurn;
        }
        SessionHistory history = context.getHistory();

        ContextCompaction checkpoint = resolveLatestCompaction(context);
        String model = history.getModelAlias();
        String requestSystemPrompt = buildSystemPrompt(model, context.getToolContext().getActiveSkills());
        FittedContext prepared = fitContext(context.getSessionId(), history, checkpoint, currentTurn, tools, true,
                requestSystemPrompt);
        List<ChatMessageRequest> messages = prepared.getMessages();
        int tokens = prepared.getInputTokens();

        if (tokens > inputBudget(model)) {
            List<ChatMessageRequest> shortened = ContextUtils.omitLargeToolResults(messages);
            if (!shortened.equals(messages)) {
                messages = shortened;
                tokens = estimator.estimateContextTokens(model, messages, tools);
            }
            if (tokens > inputBudget(model)) {
                ChatMessageResponse response = new ChatMessageResponse();
                response.setContent(CONTEXT_LIMIT_MESSAGE);
                return Optional.of(response);
            }
        }
        context.getToolContext().reportProgress("Думаю");

        return liteLlmClient.request(model, messages, tools, maxOutputTokens, toolCallsAllowed, status -> {
            if (status == HttpStatus.PAYMENT_REQUIRED.value()) {
                context.getToolContext().setModelPaymentRequired(true);
            }
        });
    }

    public void checkAfterTurn(SessionContext context, List<ChatMessageRequest> generated, List<ChatToolDefinition> tools) {
        SessionHistory history = context.getHistory();
        ContextCompaction checkpoint = resolveLatestCompaction(context);

        List<ChatMessageRequest> currentTurn = ContextUtils.buildCurrentTurn(context.getUserMessage(), generated);
        List<ChatMessageRequest> messages = ContextUtils.buildChatPrompt(objectMapper, buildSystemPrompt(history.getModelAlias(), Map.of()), history.getModelAlias(),
                remaining(history, checkpoint), checkpoint, currentTurn);
        if (estimator.reserveEstimateBySize(messages, tools) >= compactionThreshold(history.getModelAlias())) {
            eventPublisher.publishEvent(new SessionContextCheckRequested(context.getSessionId()));
        }
    }

    public void compactAfterTurn(UUID sessionId, List<ChatToolDefinition> tools) {
        SessionHistory history = imageContextService.prepareHistory(sessionHistoryService.loadHistoryForUpdate(sessionId), null);
        fitContext(sessionId, history, history.getCompaction(), List.of(), tools, false, buildSystemPrompt(history.getModelAlias(), Map.of()));
    }

    private FittedContext fitContext(UUID sessionId, SessionHistory sessionHistory,
                                      ContextCompaction checkpoint, List<ChatMessageRequest> currentTurn,
                                      List<ChatToolDefinition> tools, boolean requiredForRequest, String requestSystemPrompt) {
        String model = sessionHistory.getModelAlias();
        List<SessionMessage> history = remaining(sessionHistory, checkpoint);
        List<ChatMessageRequest> messages = ContextUtils.buildChatPrompt(objectMapper, requestSystemPrompt, model, history,
                checkpoint, currentTurn);
        int tokens = estimator.estimateContextTokens(model, messages, tools);

        for (int attempt = 0; attempt < settings.getMaxCompactionsPerRequest() && tokens >= compactionThreshold(model); attempt++) {
            int preferredEnd = Math.max(0, history.size() - settings.getRecentMessagesCount());
            int end = ContextUtils.findTurnBoundaryAtOrBefore(history, preferredEnd);

            if (end == 0 && requiredForRequest && tokens > inputBudget(model)) {
                end = history.size();
            }

            if (end == 0) {
                break;
            }

            Optional<ContextCompaction> candidate = compactor.summarizeContext(sessionId, checkpoint, history, end);
            if (candidate.isEmpty()) {
                break;
            }

            ContextCompaction summary = candidate.get();
            List<SessionMessage> tail = remaining(sessionHistory, summary);
            List<ChatMessageRequest> compacted = ContextUtils.buildChatPrompt(objectMapper, requestSystemPrompt, model, tail,
                    summary, currentTurn);
            int compactedTokens = estimator.estimateContextTokens(model, compacted, tools);
            if (compactedTokens >= tokens) {
                break;
            }

            checkpoint = compactionRepository.save(summary);
            history = tail;
            messages = compacted;
            tokens = compactedTokens;
        }
        return new FittedContext(messages, tokens);
    }

    private String buildSystemPrompt(String modelAlias, Map<String, String> activeSkills) {
        String modelName = AiModel.findByAlias(modelAlias).map(AiModel::getLabel).orElse(modelAlias);
        var prompt = new StringBuilder(systemPrompt)
                .append("\n\nМодель, выбранная для текущего запроса — ").append(modelName).append('.');
        var catalog = skillManagerService.getSkills();
        if (catalog.isEmpty()) {
            return prompt.toString();
        }

        prompt.append("\n\nДоступные навыки (имя и описание):\n")
                .append(objectMapper.writeValueAsString(catalog));
        activeSkills.forEach((name, content) -> prompt.append("\n\nАктивированный навык ").append(name)
                .append("\n").append(content));
        return prompt.toString();
    }

    private ContextCompaction resolveLatestCompaction(SessionContext context) {
        return sessionHistoryService.findLatestCompaction(context.getSessionId())
                .orElse(context.getHistory().getCompaction());
    }

    private List<SessionMessage> remaining(SessionHistory history, ContextCompaction checkpoint) {
        if (checkpoint == null || checkpoint == history.getCompaction()) {
            return history.getMessages();
        }
        return history.getMessages().stream()
                .filter(message -> message.getSequenceNumber() > checkpoint.getLastSequenceNumber())
                .toList();
    }

    public Optional<ChatMessageResponse> requestWithinBudget(String model, List<ChatMessageRequest> messages) {
        int tokens = estimator.estimateContextTokens(model, messages, List.of());
        if (tokens > inputBudget(model)) {
            return Optional.empty();
        }
        return liteLlmClient.request(model, messages, List.of(), maxOutputTokens);
    }

    private int inputBudget(String model) {
        int reservedTokens = Math.max(maxOutputTokens, settings.getReservedOutputTokens());
        return settings.inputBudget(model, reservedTokens);
    }

    private double compactionThreshold(String model) {
        return inputBudget(model) * settings.getCompactionThreshold();
    }
}
