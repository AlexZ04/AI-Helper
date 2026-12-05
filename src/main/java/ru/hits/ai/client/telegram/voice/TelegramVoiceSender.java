package ru.hits.ai.client.telegram.voice;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.models.audio.GeneratedSpeech;
import ru.hits.ai.client.telegram.core.TelegramClient;

import java.util.List;

/**
 * Отправляет сгенерированную речь в Telegram.
 */
@Service
@RequiredArgsConstructor
public class TelegramVoiceSender {

    private final TelegramClient client;

    public void send(long chatId, List<GeneratedSpeech> messages) {
        for (GeneratedSpeech speech : messages) {
            if (!client.sendVoice(chatId, speech.getData())) {
                client.sendMessage(chatId, "Не удалось отправить голосовое сообщение в Telegram. Текст озвучки сохранён в истории диалога.");
            }
        }
    }
}
