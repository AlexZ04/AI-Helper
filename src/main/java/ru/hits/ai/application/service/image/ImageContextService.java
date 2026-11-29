package ru.hits.ai.application.service.image;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.litellm.ChatToolDefinition;
import ru.hits.ai.application.models.session.SessionHistory;
import ru.hits.ai.application.utils.image.ImageMessageUtils;
import ru.hits.ai.client.litellm.serialization.ChatMessageRequestSerializer;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ImageContextService {
    private final VisionSettings settings;
    private final ObjectMapper mapper;

    public SessionHistory prepareHistory(SessionHistory history, ChatMessageRequest currentMessage) {
        boolean hasImages = ImageMessageUtils.hasImages(currentMessage)
                || history.getMessages().stream().anyMatch(stored -> stored.getImages() != null);
        String model = settings.resolveModel(history.getModelAlias(), hasImages);
        return new SessionHistory(model, history.getCompaction(), history.getLastSequenceNumber(), history.getMessages());
    }

    public String processingStatus(List<ChatMessageRequest> messages) {
        return messages.stream().anyMatch(ImageMessageUtils::hasImages)
                ? "Анализирую изображение и готовлю ответ" : "Готовлю ответ";
    }

    public int estimateRequestTokens(List<ChatMessageRequest> messages, List<ChatToolDefinition> tools) {
        long bytes = mapper.writeValueAsBytes(tools).length;
        long imageTokens = 0;
        for (ChatMessageRequest message : messages) {
            Object content = message.getContent();
            if (ImageMessageUtils.hasImages(message)) {
                content = content == null ? "" : content;
                imageTokens += (long) message.getImages().size() * settings.getEstimatedTokensPerImage();
            }
            bytes += mapper.writeValueAsBytes(ChatMessageRequestSerializer.toApiMessage(message, content)).length;
        }
        return (int) Math.min(Integer.MAX_VALUE, 16 + Math.ceilDiv(bytes, 3) + imageTokens);
    }
}
