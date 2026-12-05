package ru.hits.ai.application.service.session;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.litellm.ChatMessageResponse;
import ru.hits.ai.application.models.session.SummaryPrompt;
import ru.hits.ai.application.utils.ContextUtils;
import ru.hits.ai.domain.entity.session.ContextCompaction;
import ru.hits.ai.domain.entity.session.SessionMessage;
import ru.hits.ai.client.litellm.LiteLlmClient;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Сжимает старые ходы диалога в сводку, чтобы сохранить их смысл в пределах окна контекста.
 */
@Service
@RequiredArgsConstructor
public class ContextCompactor {

    private static final int FIRST_TURN_FIELD_LIMIT = 256;

    private final LiteLlmClient liteLlmClient;
    private final ContextSettings settings;
    private final ContextTokenEstimator estimator;
    private final ObjectMapper objectMapper;

    public Optional<ContextCompaction> summarizeContext(UUID sessionId, ContextCompaction previous,
                                                        List<SessionMessage> history, int endExclusive) {
        String model = settings.getSummaryModel();
        int outputTokens = settings.getSummaryOutputTokens();
        int inputBudget = settings.inputBudget(model, outputTokens);
        Optional<SummaryPrompt> preparedPrompt = prepareSummaryPrompt(model, inputBudget, previous, history, endExclusive);
        if (preparedPrompt.isEmpty()) {
            return Optional.empty();
        }

        SummaryPrompt prompt = preparedPrompt.get();
        return requestSummary(model, outputTokens, prompt)
                .map(summary -> createCompaction(sessionId, prompt.getLastMessage(), summary));
    }

    private Optional<SummaryPrompt> prepareSummaryPrompt(String model, int inputBudget, ContextCompaction previous,
                                                         List<SessionMessage> history, int endExclusive) {
        while (endExclusive > 0) {
            SummaryPrompt prompt = buildSummaryPrompt(model, previous, history.subList(0, endExclusive), Integer.MAX_VALUE);
            if (prompt.getInputTokens() <= inputBudget) {
                return Optional.of(prompt);
            }

            int smallerEnd = ContextUtils.findTurnBoundaryAtOrBefore(history, endExclusive / 2);
            if (smallerEnd == 0) {
                int firstTurnEnd = ContextUtils.findEndOfFirstTurn(history, endExclusive);
                SummaryPrompt shortened = buildSummaryPrompt(model, previous, history.subList(0, firstTurnEnd),
                        FIRST_TURN_FIELD_LIMIT);
                return Optional.of(shortened).filter(candidate -> candidate.getInputTokens() <= inputBudget);
            }
            endExclusive = smallerEnd;
        }
        return Optional.empty();
    }

    private SummaryPrompt buildSummaryPrompt(String model, ContextCompaction previous, List<SessionMessage> history,
                                             int fieldLimit) {
        List<ChatMessageRequest> messages = ContextUtils.createSummaryPrompt(
                objectMapper, settings.getSummaryPrompt(), previous, history, fieldLimit);
        int inputTokens = estimator.estimateContextTokens(model, messages, List.of());
        return new SummaryPrompt(messages, inputTokens, history.getLast());
    }

    private Optional<String> requestSummary(String model, int outputTokens, SummaryPrompt prompt) {
        return liteLlmClient.request(model, prompt.getMessages(), List.of(), outputTokens)
                .filter(response -> response.getToolCalls() == null || response.getToolCalls().isEmpty())
                .map(ChatMessageResponse::getContent)
                .filter(StringUtils::hasText);
    }

    private ContextCompaction createCompaction(UUID sessionId, SessionMessage lastMessage, String summary) {
        return new ContextCompaction()
                .setSessionId(sessionId)
                .setLastMessageId(lastMessage.getId())
                .setLastSequenceNumber(lastMessage.getSequenceNumber())
                .setSummary(summary.strip())
                .setCreatedAt(Instant.now());
    }
}
