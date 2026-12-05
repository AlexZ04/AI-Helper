package ru.hits.ai.client.cli.input;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.MessageRole;
import ru.hits.ai.application.models.image.ChatImage;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.service.image.ImageProcessor;
import ru.hits.ai.application.utils.AgentMessageUtils;
import ru.hits.ai.application.utils.image.ImageMessageUtils;
import ru.hits.ai.client.cli.settings.CliMessages;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Преобразует ввод терминала и указанные в нём изображения в сообщение агента.
 */
@Service
@RequiredArgsConstructor
public class CliMessageParser {

    private static final String DEFAULT_CAPTION = "Опиши, что изображено на картинке.";
    private static final Pattern ATTACHMENT = Pattern.compile("@(?:\"([^\"]+)\"|(\\S+))");
    private static final Pattern IMAGE_NAME = Pattern.compile("(?i).*\\.(?:png|jpe?g)");

    private final ImageProcessor imageProcessor;

    public ChatMessageRequest parse(String text) {
        List<ChatImage> images = new ArrayList<>();
        StringBuilder caption = new StringBuilder();
        Matcher matcher = ATTACHMENT.matcher(text);
        while (matcher.find()) {
            String token = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            Path image = toExistingImage(token);
            if (image == null) {
                matcher.appendReplacement(caption, Matcher.quoteReplacement(matcher.group()));
            } else {
                images.add(readImage(image));
                matcher.appendReplacement(caption, "");
            }
        }
        matcher.appendTail(caption);
        if (images.isEmpty()) {
            return AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(), text);
        }

        String question = caption.toString().replaceAll("[ \\t]{2,}", " ").strip();
        return ImageMessageUtils.createMessage(question.isEmpty() ? DEFAULT_CAPTION : question, images);
    }

    private Path toExistingImage(String token) {
        if (!IMAGE_NAME.matcher(token).matches()) {
            return null;
        }
        try {
            Path path = Path.of(token);
            return Files.isRegularFile(path) ? path : null;
        } catch (InvalidPathException failure) {
            return null;
        }
    }

    private ChatImage readImage(Path path) {
        try {
            if (Files.size(path) > ImageProcessor.MAX_BYTES) {
                throw new IOException("Invalid image size");
            }
            return imageProcessor.normalize(Files.readAllBytes(path));
        } catch (IOException failure) {
            throw new IllegalArgumentException(CliMessages.IMAGE_UNREADABLE.formatted(path));
        }
    }
}
