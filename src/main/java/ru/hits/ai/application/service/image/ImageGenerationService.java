package ru.hits.ai.application.service.image;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import ru.hits.ai.application.models.image.ChatImage;
import ru.hits.ai.application.models.litellm.ImageGenerationData;
import ru.hits.ai.client.litellm.LiteLlmClient;

import java.io.IOException;
import java.util.Base64;

/**
 * Запрашивает создание изображения по текстовому описанию через LLM-шлюз.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImageGenerationService {

    private final LiteLlmClient client;
    private final ImageProcessor imageProcessor;

    @Value("${ai-helper.image-generation.model}")
    private String model;

    public ChatImage generate(String prompt, String size) throws IOException {
        try {
            var response = client.generateImage(model, prompt, size);
            if (response == null || response.getData() == null || response.getData().size() != 1
                    || response.getData().getFirst() == null) {
                throw new IOException("Модель не вернула изображение. Попробуйте уточнить описание.");
            }
            return imageProcessor.normalize(decode(response.getData().getFirst()));
        } catch (RestClientResponseException failure) {
            int status = failure.getStatusCode().value();
            log.warn("Ошибка генерации изображения для модели {}: HTTP {}", model, status);
            throw new IOException(switch (status) {
                case 402 -> "Не удалось сгенерировать изображение: OpenRouter отклонил запрос по балансу или лимиту API-ключа. Проверь баланс аккаунта и лимит ключа.";
                case 429 -> "Сервис генерации перегружен. Попробуйте позже.";
                case 401, 403 -> "Нет доступа к модели генерации. Проверьте настройки шлюза и провайдера.";
                default -> "Шлюз не смог сгенерировать изображение. Код: " + status;
            });
        } catch (RestClientException | HttpMessageConversionException failure) {
            log.warn("Не удалось получить изображение для модели {}: {}", model, failure.getClass().getSimpleName());
            throw new IOException("Не удалось получить изображение от шлюза. Попробуйте позже.");
        } catch (IllegalArgumentException failure) {
            throw new IOException("Шлюз вернул некорректные данные изображения.");
        }
    }

    private byte[] decode(ImageGenerationData image) throws IOException {
        String encoded = image.getBase64();
        if (!StringUtils.hasText(encoded) && StringUtils.hasText(image.getUrl()) && image.getUrl().startsWith("data:image/")) {
            encoded = image.getUrl();
        }
        if (!StringUtils.hasText(encoded)) {
            throw new IOException("Шлюз не вернул данные изображения в формате base64.");
        }
        if (encoded.startsWith("data:")) {
            int delimiter = encoded.indexOf(',');
            if (delimiter < 0 || !encoded.substring(0, delimiter).endsWith(";base64")) {
                throw new IOException("Шлюз вернул некорректный формат изображения.");
            }
            encoded = encoded.substring(delimiter + 1);
        }
        long maxEncodedLength = 4L * Math.ceilDiv(ImageProcessor.MAX_BYTES, 3);
        if (encoded.length() > maxEncodedLength) {
            throw new IOException("Сгенерированное изображение превышает допустимый размер.");
        }
        return Base64.getDecoder().decode(encoded);
    }
}
