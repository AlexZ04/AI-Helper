package ru.hits.ai.application.utils.image;

import lombok.experimental.UtilityClass;
import ru.hits.ai.application.enums.MessageRole;
import ru.hits.ai.application.models.image.ChatImage;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.utils.AgentMessageUtils;
import ru.hits.ai.domain.entity.session.SessionMessage;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@UtilityClass
public class ImageMessageUtils {
    private final TypeReference<List<ChatImage>> IMAGES_TYPE = new TypeReference<>() {};

    public boolean hasImages(ChatMessageRequest message) {
        return message != null && message.getImages() != null && !message.getImages().isEmpty();
    }

    public List<ChatMessageRequest> attachToAnswer(List<ChatMessageRequest> messages, List<ChatImage> images) {
        if (images.isEmpty()) return messages;
        List<ChatMessageRequest> result = new ArrayList<>(messages);
        ChatMessageRequest answer;
        if (result.isEmpty() || !MessageRole.ASSISTANT.toApiValue().equals(result.getLast().getRole())) {
            answer = AgentMessageUtils.createMessage(MessageRole.ASSISTANT.toApiValue(), "Изображение готово.");
            result.add(answer);
        } else {
            answer = result.getLast();
            if (answer.getContent() == null || answer.getContent().isBlank()) answer.setContent("Изображение готово.");
        }
        answer.setImages(List.copyOf(images));
        return List.copyOf(result);
    }

    public ChatMessageRequest createMessage(String text, List<ChatImage> images) {
        ChatMessageRequest message = AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(), text);
        message.setImages(List.copyOf(images));
        return message;
    }

    public Object apiContent(ChatMessageRequest message) {
        if (!hasImages(message)) return message.getContent();
        List<Map<String, Object>> parts = new ArrayList<>();
        if (message.getContent() != null && !message.getContent().isBlank()) {
            parts.add(Map.of("type", "text", "text", message.getContent()));
        }
        message.getImages().forEach(image -> parts.add(Map.of("type", "image_url",
                "image_url", Map.of("url", image.dataUrl()))));
        return parts;
    }

    public String serializeImages(ObjectMapper mapper, ChatMessageRequest message) {
        return hasImages(message) ? mapper.writeValueAsString(message.getImages()) : null;
    }

    public ChatMessageRequest restoreMessage(ObjectMapper mapper, SessionMessage stored) {
        ChatMessageRequest message = AgentMessageUtils.createMessage(stored.getRole().toApiValue(), stored.getContent());
        if (stored.getImages() != null && stored.getRole() == MessageRole.USER) {
            message.setImages(mapper.readValue(stored.getImages(), IMAGES_TYPE));
        }
        return message;
    }

    public String historyText(SessionMessage stored) {
        if (stored.getImages() == null) return stored.getContent();
        return (stored.getContent() == null ? "" : stored.getContent())
                + "\n[Прикреплено изображение; его разбор см. в ответах ассистента.]";
    }

    public List<ChatMessageRequest> restoreAttachments(ObjectMapper mapper, List<SessionMessage> history) {
        return history.stream().filter(stored -> stored.getImages() != null)
                .map(stored -> createMessage((stored.getRole() == MessageRole.ASSISTANT
                                ? "Изображение, созданное ассистентом: " : "Изображение из предыдущего сообщения пользователя: ")
                                + stored.getContent(),
                        mapper.readValue(stored.getImages(), IMAGES_TYPE)))
                .toList();
    }

    public List<ChatMessageRequest> restoreGeneratedAttachments(ObjectMapper mapper, List<SessionMessage> history) {
        return restoreAttachments(mapper, history.stream()
                .filter(stored -> stored.getRole() == MessageRole.ASSISTANT).toList());
    }
}
