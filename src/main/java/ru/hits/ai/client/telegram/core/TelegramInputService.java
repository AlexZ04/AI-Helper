package ru.hits.ai.client.telegram.core;

import com.pengrad.telegrambot.model.Message;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.MessageRole;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.utils.AgentMessageUtils;
import ru.hits.ai.client.telegram.image.TelegramImageService;
import ru.hits.ai.client.telegram.settings.TelegramMessages;

import java.util.Objects;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
public class TelegramInputService {
    private final TelegramImageService imageService;

    public ChatMessageRequest read(Message message, Consumer<String> progress) {
        if (imageService.supports(message)) {
            progress.accept("Получаю изображение");
            try {
                return imageService.readMessage(message);
            } catch (IllegalArgumentException failure) {
                throw new TelegramInputException(failure.getMessage());
            }
        }
        String text = Objects.requireNonNullElse(message.text(), "");
        if (text.isBlank()) throw new TelegramInputException(TelegramMessages.AGENT_TEXT_REQUIRED);
        return AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(), text);
    }
}
