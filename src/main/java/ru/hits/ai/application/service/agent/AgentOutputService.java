package ru.hits.ai.application.service.agent;

import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.MessageRole;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.utils.AgentMessageUtils;
import ru.hits.ai.application.utils.image.ImageMessageUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Готовит сообщения для истории и добавляет текст озвученного ответа.
 */
@Service
public class AgentOutputService {

    public List<ChatMessageRequest> prepareMessages(List<ChatMessageRequest> messages, ToolExecutionContext context) {
        List<ChatMessageRequest> result = ImageMessageUtils.attachToAnswer(messages, context.getGeneratedImages());
        if (context.getGeneratedSpeech().isEmpty()) return result;
        result = new ArrayList<>(result);
        if (result.isEmpty() || !MessageRole.ASSISTANT.toApiValue().equals(result.getLast().getRole())) {
            result.add(AgentMessageUtils.createMessage(MessageRole.ASSISTANT.toApiValue(), "Голосовое сообщение готово."));
        } else if (result.getLast().getContent() == null || result.getLast().getContent().isBlank()) {
            result.getLast().setContent("Голосовое сообщение готово.");
        }
        return List.copyOf(result);
    }
}
