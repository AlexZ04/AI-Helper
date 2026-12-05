package ru.hits.ai.client.telegram.video;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.client.telegram.core.TelegramClient;

/**
 * Доставляет результат генерации видео в Telegram.
 */
@Service
@RequiredArgsConstructor
public class TelegramVideoSender {

    private final TelegramClient client;

    public boolean send(long chatId, String url, String caption) {
        return client.sendVideo(chatId, url, caption);
    }

    public boolean send(long chatId, byte[] video, String caption) {
        return client.sendVideo(chatId, video, caption);
    }
}
