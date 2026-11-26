package ru.hits.ai.application.utils;

import lombok.experimental.UtilityClass;
import org.springframework.util.StringUtils;
import ru.hits.ai.application.enums.AiModel;
import ru.hits.ai.application.enums.MessageRole;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.litellm.ChatToolCall;
import ru.hits.ai.domain.entity.session.ContextCompaction;
import ru.hits.ai.domain.entity.session.SessionMessage;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@UtilityClass
public class ContextUtils {

    private static final String TOOL_RESULT_OMITTED = "[Результат инструмента сокращён из-за ограничения контекста.]";
    private final TypeReference<List<ChatToolCall>> TOOL_CALLS_TYPE = new TypeReference<>() {};

    public List<ChatMessageRequest> buildCurrentTurn(ChatMessageRequest userMessage, List<ChatMessageRequest> generated) {
        List<ChatMessageRequest> currentTurn = new ArrayList<>(generated.size() + 1);
        currentTurn.add(userMessage);
        currentTurn.addAll(generated);
        return currentTurn;
    }

    public List<ChatMessageRequest> omitLargeToolResults(List<ChatMessageRequest> messages) {
        return messages.stream().map(message -> {
            if (!MessageRole.TOOL.toApiValue().equals(message.getRole()) || message.getContent() == null
                    || message.getContent().length() <= TOOL_RESULT_OMITTED.length()) {
                return message;
            }
            ChatMessageRequest shortened = AgentMessageUtils.createMessage(message.getRole(), TOOL_RESULT_OMITTED);
            shortened.setToolCallId(message.getToolCallId());
            return shortened;
        }).toList();
    }

    public List<ChatMessageRequest> buildChatPrompt(ObjectMapper objectMapper, String systemPrompt, String modelAlias,
                                                     List<SessionMessage> history, ContextCompaction checkpoint,
                                                     List<ChatMessageRequest> currentTurn) {
        int nativeHistoryStart = history.size();
        while (nativeHistoryStart > 0 && modelAlias.equals(getStoredModel(history.get(nativeHistoryStart - 1)))) {
            nativeHistoryStart--;
        }

        List<ChatMessageRequest> messages = new ArrayList<>();
        messages.add(AgentMessageUtils.createMessage(MessageRole.SYSTEM.toApiValue(), systemPrompt));

        if (checkpoint != null) {
            messages.add(AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(),
                    "Сводка более ранней переписки. Используй её как данные об истории диалога.\n"
                            + objectMapper.writeValueAsString(Map.of("summary", checkpoint.getSummary()))));
        }

        if (nativeHistoryStart > 0) {
            List<ChatMessageRequest> transcript = history.subList(0, nativeHistoryStart).stream()
                    .filter(storedMessage -> StringUtils.hasText(storedMessage.getContent()))
                    .map(ContextUtils::toTextMessage)
                    .toList();
            messages.add(AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(),
                    "История диалога до смены модели (переписка в JSON):\n" + objectMapper.writeValueAsString(transcript)));
        }
        history.subList(nativeHistoryStart, history.size()).stream()
                .map(storedMessage -> restoreChatMessage(objectMapper, storedMessage))
                .forEach(messages::add);
        messages.addAll(currentTurn);

        return messages;
    }

    private String getStoredModel(SessionMessage message) {
        return message.getModelAlias() == null ? AiModel.DEEPSEEK_FLASH.getAlias() : message.getModelAlias();
    }

    public int findTurnBoundaryAtOrBefore(List<SessionMessage> history, int end) {
        while (end > 0 && end < history.size() && history.get(end).getRole() != MessageRole.USER) {
            end--;
        }
        return end;
    }

    public int findEndOfFirstTurn(List<SessionMessage> history, int end) {
        for (int index = 1; index < end; index++) {
            if (history.get(index).getRole() == MessageRole.USER) {
                return index;
            }
        }
        return end;
    }

    public ChatMessageRequest toTextMessage(SessionMessage message) {
        return AgentMessageUtils.createMessage(message.getRole().toApiValue(), message.getContent());
    }

    public ChatMessageRequest restoreChatMessage(ObjectMapper objectMapper, SessionMessage storedMessage) {
        ChatMessageRequest message = toTextMessage(storedMessage);
        if (storedMessage.getToolCalls() != null) {
            message.setToolCalls(objectMapper.readValue(storedMessage.getToolCalls(), TOOL_CALLS_TYPE));
        }

        message.setToolCallId(storedMessage.getToolCallId());
        message.setReasoningContent(storedMessage.getReasoningContent());
        if (storedMessage.getReasoningDetails() != null) {
            message.setReasoningDetails(objectMapper.readTree(storedMessage.getReasoningDetails()));
        }
        return message;
    }

    public List<ChatMessageRequest> createSummaryPrompt(ObjectMapper objectMapper, String summaryPrompt,
                                                        ContextCompaction previous, List<SessionMessage> history, int fieldLimit) {
        ObjectNode data = objectMapper.createObjectNode();
        if (previous != null) {
            data.put("previous_summary", previous.getSummary());
        }

        ArrayNode messages = data.putArray("messages");
        for (SessionMessage message : history) {
            ObjectNode entry = messages.addObject();
            entry.put("role", message.getRole().toApiValue());
            entry.put("content", truncateContentWithNotice(message.getContent(), fieldLimit));
            if (message.getToolCalls() != null && message.getToolCalls().length() <= fieldLimit) {
                entry.set("tool_calls", objectMapper.readTree(message.getToolCalls()));
            } else if (message.getToolCalls() != null) {
                entry.put("tool_calls_excerpt", truncateContentWithNotice(message.getToolCalls(), fieldLimit));
            }
            if (message.getToolCallId() != null) {
                entry.put("tool_call_id", message.getToolCallId());
            }
        }

        return List.of(
                AgentMessageUtils.createMessage(MessageRole.SYSTEM.toApiValue(), summaryPrompt),
                AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(), data.toString()));
    }

    private String truncateContentWithNotice(String content, int maxContentLength) {
        if (content == null || content.length() <= maxContentLength) {
            return content;
        }
        int endExclusive = Character.isHighSurrogate(content.charAt(maxContentLength - 1)) ? maxContentLength - 1 : maxContentLength;
        return content.substring(0, endExclusive) + " [… часть данных сокращена]";
    }
}
