package ru.hits.ai.application.service.audio;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import ru.hits.ai.application.models.audio.GeneratedSpeech;
import ru.hits.ai.client.litellm.LiteLlmClient;

import java.io.IOException;

/**
 * Преобразует текст в аудио через LLM-шлюз.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SpeechGenerationService {

    private static final int MAX_AUDIO_BYTES = 10 * 1024 * 1024;

    private final LiteLlmClient client;

    @Value("${ai-helper.speech-generation.model}")
    private String model;

    @Value("${ai-helper.speech-generation.voice}")
    private String voice;

    public GeneratedSpeech generate(String text) throws IOException {
        if (!model.endsWith(":free")) {
            throw new IOException("Для генерации речи разрешены только бесплатные модели OpenRouter с суффиксом :free.");
        }
        try {
            byte[] audio = client.generateSpeech(model, text, voice);
            if (audio == null || audio.length < 3) {
                throw new IOException("Модель не вернула голосовое сообщение.");
            }
            if (audio.length > MAX_AUDIO_BYTES) {
                throw new IOException("Голосовое сообщение слишком большое. Сократи текст озвучки.");
            }
            boolean hasId3 = audio[0] == 'I' && audio[1] == 'D' && audio[2] == '3';
            boolean hasFrame = (audio[0] & 0xff) == 0xff && (audio[1] & 0xe0) == 0xe0;
            if (!hasId3 && !hasFrame) {
                throw new IOException("Шлюз вернул данные, которые не являются MP3-аудио.");
            }
            return new GeneratedSpeech(audio, text);
        } catch (RestClientResponseException failure) {
            int status = failure.getStatusCode().value();
            log.warn("Ошибка генерации речи для модели {}: HTTP {}", model, status);
            throw new IOException(switch (status) {
                case 402 -> "Бесплатная генерация речи недоступна для текущего аккаунта или лимита ключа. Платная модель не использовалась.";
                case 404 -> "Бесплатная голосовая модель сейчас недоступна. Платная модель не использовалась.";
                case 429 -> "Исчерпан лимит бесплатной генерации речи. Попробуй позже.";
                case 401, 403 -> "Нет доступа к бесплатной голосовой модели. Проверь настройки шлюза и API-ключа.";
                default -> "Не удалось сгенерировать речь. Код ответа шлюза: " + status;
            });
        } catch (RestClientException | HttpMessageConversionException failure) {
            log.warn("Не удалось получить речь для модели {}: {}", model, failure.getClass().getSimpleName());
            throw new IOException("Не удалось получить голосовое сообщение от шлюза. Попробуй позже.");
        }
    }
}
