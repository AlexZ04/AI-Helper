package ru.hits.ai.client.telegram.image;

import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.model.PhotoSize;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.service.image.ImageProcessor;
import ru.hits.ai.application.utils.image.ImageMessageUtils;
import ru.hits.ai.client.telegram.file.TelegramFileService;

import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Преобразует Telegram-сообщение с изображением в запрос к агенту.
 */
@Service
@RequiredArgsConstructor
public class TelegramImageService {
    private final TelegramFileService fileService;
    private final ImageProcessor imageProcessor;

    public boolean supports(Message message) {
        return (message.photo() != null && message.photo().length > 0) || message.document() != null;
    }

    public ChatMessageRequest readMessage(Message message) {
        String fileId;
        Long size;
        if (message.photo() != null && message.photo().length > 0) {
            PhotoSize photo = Arrays.stream(message.photo())
                    .max(Comparator.comparingLong(p -> (long) p.width() * p.height())).orElseThrow();
            fileId = photo.fileId();
            size = photo.fileSize();
        } else {
            var document = message.document();
            String mime = document.mimeType();
            String name = document.fileName() == null ? "" : document.fileName().toLowerCase(Locale.ROOT);
            if (!("image/jpeg".equals(mime) || "image/png".equals(mime)
                    || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png"))) {
                throw new IllegalArgumentException("Отправь фото или изображение в формате PNG/JPEG.");
            }
            fileId = document.fileId();
            size = document.fileSize();
        }
        if (size != null && size > ImageProcessor.MAX_BYTES) {
            throw new IllegalArgumentException("Изображение слишком большое. Максимум — 10 МБ.");
        }
        try {
            var image = imageProcessor.normalize(fileService.download(fileId, ImageProcessor.MAX_BYTES));
            String caption = Objects.requireNonNullElse(message.caption(), "").strip();
            if (caption.isEmpty()) caption = "Опиши, что изображено на картинке.";
            return ImageMessageUtils.createMessage(caption, List.of(image));
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new IllegalArgumentException("Загрузка изображения прервана. Попробуй ещё раз.");
        } catch (IOException | RuntimeException failure) {
            throw new IllegalArgumentException("Не удалось прочитать изображение. Отправь PNG/JPEG до 10 МБ и 20 мегапикселей.");
        }
    }
}
