package ru.hits.ai.application.service.session;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import ru.hits.ai.application.enums.AiModel;
import ru.hits.ai.application.enums.MessageRole;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.litellm.ChatToolCall;
import ru.hits.ai.application.models.session.SessionContext;
import ru.hits.ai.application.models.session.SessionHistory;
import ru.hits.ai.application.utils.AgentMessageUtils;
import ru.hits.ai.domain.entity.session.SessionMessage;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ContextService {

    private static final TypeReference<List<ChatToolCall>> TOOL_CALLS_TYPE = new TypeReference<>() {};

    private final SessionHistoryService sessionHistoryService;
    private final ObjectMapper objectMapper;

    @Value("${ai-helper.agent.system-prompt}")
    private String systemPrompt;

    public SessionContext createContext(UUID sessionId, String message) {
        SessionHistory sessionHistory = sessionHistoryService.loadHistoryForUpdate(sessionId);
        List<SessionMessage> history = sessionHistory.getMessages();
        String modelAlias = sessionHistory.getModelAlias();
        int nativeHistoryStart = history.size();
        while (nativeHistoryStart > 0 && modelAlias.equals(getStoredModel(history.get(nativeHistoryStart - 1)))) {
            nativeHistoryStart--;
        }

        List<ChatMessageRequest> messages = new ArrayList<>();
        messages.add(AgentMessageUtils.createMessage(MessageRole.SYSTEM.toApiValue(), systemPrompt));
        if (nativeHistoryStart > 0) {
            List<ChatMessageRequest> transcript = history.subList(0, nativeHistoryStart).stream()
                    .filter(storedMessage -> StringUtils.hasText(storedMessage.getContent()))
                    .map(storedMessage -> AgentMessageUtils.createMessage(storedMessage.getRole().toApiValue(), storedMessage.getContent()))
                    .toList();
            messages.add(AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(),
                    "История диалога до смены модели (переписка в JSON):\n" + objectMapper.writeValueAsString(transcript)));
        }
        history.subList(nativeHistoryStart, history.size()).stream().map(this::toChatMessage).forEach(messages::add);

        ChatMessageRequest userMessage = AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(), message);
        messages.add(userMessage);
        return new SessionContext(modelAlias, List.copyOf(messages), history.size(), userMessage);
    }

    private String getStoredModel(SessionMessage message) {
        return message.getModelAlias() == null ? AiModel.DEEPSEEK_FLASH.getAlias() : message.getModelAlias();
    }

    private ChatMessageRequest toChatMessage(SessionMessage storedMessage) {
        ChatMessageRequest message = AgentMessageUtils.createMessage(storedMessage.getRole().toApiValue(), storedMessage.getContent());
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
}
