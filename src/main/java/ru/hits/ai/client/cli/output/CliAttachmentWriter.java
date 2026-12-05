package ru.hits.ai.client.cli.output;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.models.audio.GeneratedSpeech;
import ru.hits.ai.application.models.image.ChatImage;
import ru.hits.ai.client.cli.settings.CliMessages;
import ru.hits.ai.client.cli.settings.CliSettings;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Сохраняет полученные от агента вложения для пользователя CLI.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CliAttachmentWriter {

    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
            .withZone(ZoneId.systemDefault());
    private static final Pattern DATA_URL = Pattern.compile("^data:image/([a-zA-Z0-9.+-]+);[^,]*,");

    private final CliSettings settings;

    public List<String> saveImages(List<ChatImage> images) {
        List<String> messages = new ArrayList<>();
        for (ChatImage image : images) {
            Matcher dataUrl = DATA_URL.matcher(image.dataUrl());
            String extension = dataUrl.find() ? dataUrl.group(1).toLowerCase(Locale.ROOT).replace("jpeg", "jpg") : "img";
            try {
                byte[] content = Base64.getDecoder().decode(image.dataUrl().substring(image.dataUrl().indexOf(',') + 1));
                messages.add(save(content, "image", extension)
                        .map(path -> CliMessages.IMAGE_SAVED.formatted(path))
                        .orElseGet(() -> CliMessages.FILE_SAVE_FAILED.formatted("image." + extension)));
            } catch (IllegalArgumentException failure) {
                log.warn("Не удалось декодировать изображение CLI");
                messages.add(CliMessages.FILE_SAVE_FAILED.formatted("image." + extension));
            }
        }
        return messages;
    }

    public List<String> saveSpeech(List<GeneratedSpeech> speeches) {
        List<String> messages = new ArrayList<>();
        for (GeneratedSpeech speech : speeches) {
            messages.add(save(speech.getData(), "speech", "mp3")
                    .map(path -> CliMessages.SPEECH_SAVED.formatted(path))
                    .orElseGet(() -> CliMessages.FILE_SAVE_FAILED.formatted("speech.mp3")));
        }
        return messages;
    }

    private Optional<Path> save(byte[] content, String prefix, String extension) {
        try {
            Path directory = Files.createDirectories(Path.of(settings.getOutputDirectory()));
            Path file = Files.createTempFile(directory,
                    prefix + "-" + FILE_TIME.format(Instant.now()) + "-", "." + extension);
            Files.write(file, content);
            return Optional.of(file.toAbsolutePath());
        } catch (IOException | IllegalArgumentException failure) {
            log.warn("Не удалось сохранить файл CLI: {}", failure.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
