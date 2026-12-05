package ru.hits.ai.client.telegram.voice;

import com.pengrad.telegrambot.model.Voice;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import ru.hits.ai.client.litellm.LiteLlmClient;
import ru.hits.ai.client.telegram.core.TelegramInputException;
import ru.hits.ai.client.telegram.file.TelegramFileService;
import ru.hits.ai.application.messages.AgentMessages;
import ru.hits.ai.client.telegram.settings.TelegramMessages;

import java.io.IOException;
import java.util.Locale;
import java.util.Objects;

/**
 * Скачивает и расшифровывает голосовые сообщения из Telegram.
 */
@Service
@RequiredArgsConstructor
public class TelegramVoiceService {

    private final TelegramFileService fileService;
    private final LiteLlmClient liteLlmClient;

    @Value("${ai-helper.voice.model}")
    private String model;

    @Value("${ai-helper.voice.max-duration-seconds}")
    private int maxDurationSeconds;

    @Value("${ai-helper.voice.max-file-bytes}")
    private int maxFileBytes;

    public String transcribeVoice(Voice voice) {
        if (voice.duration() != null && voice.duration() > maxDurationSeconds) {
            throw new TelegramInputException(TelegramMessages.VOICE_TOO_LONG.formatted(maxDurationSeconds));
        }
        if (voice.fileSize() != null && voice.fileSize() > maxFileBytes) {
            throw new TelegramInputException(TelegramMessages.VOICE_TOO_LARGE);
        }

        String filename = resolveFilename(voice.mimeType());
        byte[] audio = downloadFile(voice.fileId());
        if (audio.length == 0) {
            throw new TelegramInputException(TelegramMessages.VOICE_EMPTY);
        }

        try {
            return liteLlmClient.transcribeAudio(model, audio, filename)
                    .orElseThrow(() -> new TelegramInputException(TelegramMessages.VOICE_EMPTY));
        } catch (RestClientResponseException failure) {
            int status = failure.getStatusCode().value();
            throw new TelegramInputException(status == HttpStatus.PAYMENT_REQUIRED.value()
                    ? AgentMessages.MODEL_PAYMENT_REQUIRED : TelegramMessages.VOICE_TRANSCRIPTION_FAILED);
        } catch (RestClientException | HttpMessageConversionException failure) {
            throw new TelegramInputException(TelegramMessages.VOICE_TRANSCRIPTION_FAILED);
        }
    }

    private byte[] downloadFile(String fileId) {
        try {
            return fileService.download(fileId, maxFileBytes);
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new TelegramInputException(TelegramMessages.VOICE_DOWNLOAD_INTERRUPTED);
        } catch (IOException failure) {
            throw new TelegramInputException(TelegramMessages.VOICE_DOWNLOAD_FAILED);
        }
    }

    private String resolveFilename(String mimeType) {
        return switch (Objects.requireNonNullElse(mimeType, "").toLowerCase(Locale.ROOT)) {
            case "", "audio/ogg", "audio/opus", "application/ogg", "application/octet-stream" -> "voice.ogg";
            case "audio/mpeg", "audio/mp3" -> "voice.mp3";
            case "audio/mp4", "audio/m4a", "audio/x-m4a" -> "voice.m4a";
            default -> throw new TelegramInputException(TelegramMessages.VOICE_FORMAT_UNSUPPORTED);
        };
    }
}
