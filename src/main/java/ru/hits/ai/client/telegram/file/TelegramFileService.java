package ru.hits.ai.client.telegram.file;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ru.hits.ai.client.telegram.core.TelegramClient;
import ru.hits.ai.client.telegram.settings.TelegramBaseSettings;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.time.Duration;

/**
 * Скачивает вложения из Telegram с ограничением размера.
 */
@Service
@RequiredArgsConstructor
public class TelegramFileService {
    private final TelegramClient client;
    private final TelegramBaseSettings settings;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Value("${ai-helper.telegram.bot-token}")
    private String token;

    public byte[] download(String fileId, int maxBytes) throws IOException, InterruptedException {
        var response = client.getFile(fileId);
        if (!response.isOk() || response.file() == null || response.file().filePath() == null) {
            throw new IOException("Telegram не вернул файл.");
        }
        var file = response.file();
        if (file.fileSize() != null && file.fileSize() > maxBytes) {
            throw new IOException("Файл превышает допустимый размер.");
        }
        URI uri = URI.create(settings.getApiBaseUrl().replaceFirst("/+$", "")
                + "/file/bot" + token + "/" + file.filePath());
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30)).GET().build();
        var downloaded = httpClient.send(request, info -> new LimitedFileBodySubscriber(maxBytes));
        if (downloaded.statusCode() != 200) {
            throw new IOException("Telegram не смог передать файл.");
        }
        return downloaded.body();
    }

    @PreDestroy
    public void close() {
        httpClient.shutdownNow();
    }
}
