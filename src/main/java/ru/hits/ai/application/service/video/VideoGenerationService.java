package ru.hits.ai.application.service.video;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import ru.hits.ai.application.enums.VideoJobStatus;
import ru.hits.ai.application.models.litellm.VideoGenerationRequestBody;
import ru.hits.ai.client.litellm.LiteLlmClient;
import ru.hits.ai.domain.entity.video.VideoGenerationJob;
import ru.hits.ai.domain.repository.VideoGenerationJobRepository;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Отправляет запрос на генерацию видео и сохраняет задание для последующей проверки.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VideoGenerationService {

    private final LiteLlmClient client;
    private final VideoGenerationSettings settings;
    private final VideoGenerationJobRepository repository;

    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = IOException.class)
    public VideoGenerationJob submit(UUID sessionId, String ownerId, String prompt, int duration, String aspectRatio, boolean audio) throws IOException {
        var active = repository.findFirstByOwnerIdAndStatusOrderByCreatedAtDesc(ownerId, VideoJobStatus.PENDING);
        if (active.isPresent()) return active.get();
        Instant now = Instant.now();
        VideoGenerationJob job = repository.saveAndFlush(new VideoGenerationJob()
                .setSessionId(sessionId).setOwnerId(ownerId).setChatId(Long.parseLong(ownerId))
                .setModel(settings.getModel()).setPrompt(prompt).setCreatedAt(now)
                .setStatus(VideoJobStatus.PENDING).setNextPollAt(now));
        try {
            var response = client.createVideo(new VideoGenerationRequestBody(settings.getModel(), prompt,
                    duration, settings.getResolution(), aspectRatio, audio));
            if (response == null || response.getId() == null || !response.getId().matches("[A-Za-z0-9_-]{1,200}")) {
                throw new IOException("Шлюз не подтвердил запуск видео. Не запускай генерацию повторно автоматически.");
            }
            job.setProviderJobId(response.getId());
            return job;
        } catch (RestClientResponseException failure) {
            int status = failure.getStatusCode().value();
            log.warn("Ошибка запуска видео для модели {}: HTTP {}", settings.getModel(), status);
            String message = switch (status) {
                case 402 -> "Не удалось запустить видео: OpenRouter отклонил запрос по балансу или лимиту API-ключа.";
                case 429 -> "Сервис генерации видео перегружен. Попробуй позже.";
                case 401, 403 -> "Нет доступа к модели генерации видео. Проверь настройки шлюза и API-ключа.";
                default -> "Не удалось запустить видео. Код ответа шлюза: " + status;
            };
            job.setStatus(VideoJobStatus.FAILED).setErrorMessage(message);
            throw new IOException(message);
        } catch (RestClientException | HttpMessageConversionException failure) {
            String message = "Не удалось подтвердить запуск видео. Не запускай генерацию повторно автоматически.";
            job.setStatus(VideoJobStatus.FAILED).setErrorMessage(message);
            log.warn("Не удалось подтвердить запуск видео: {}", failure.getClass().getSimpleName());
            throw new IOException(message);
        } catch (IOException failure) {
            job.setStatus(VideoJobStatus.FAILED).setErrorMessage(failure.getMessage());
            throw failure;
        }
    }

    @Transactional(readOnly = true)
    public List<VideoGenerationJob> findJobs(String ownerId, String id) {
        if (id == null || id.isBlank()) {
            return repository.findByOwnerIdOrderByCreatedAtDesc(ownerId, PageRequest.ofSize(5));
        }
        return repository.findByIdAndOwnerId(UUID.fromString(id), ownerId).stream().toList();
    }
}
