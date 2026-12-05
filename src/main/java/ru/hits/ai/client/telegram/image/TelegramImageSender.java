package ru.hits.ai.client.telegram.image;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.models.image.ChatImage;
import ru.hits.ai.client.telegram.core.TelegramClient;

import java.util.Base64;
import java.util.List;

/**
 * Доставляет созданные изображения в Telegram.
 */
@Service
@RequiredArgsConstructor
public class TelegramImageSender {

    private final TelegramClient client;

    public void send(long chatId, List<ChatImage> images) {
        for (ChatImage image : images) {
            String encoded = image.dataUrl().substring(image.dataUrl().indexOf(',') + 1);
            if (!client.sendPhoto(chatId, Base64.getDecoder().decode(encoded))) {
                client.sendMessage(chatId, "Не удалось отправить изображение в Telegram. Оно сохранено в истории диалога.");
            }
        }
    }
}
