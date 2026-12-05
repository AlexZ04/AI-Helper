package ru.hits.ai.infrastructure.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientResponseException;
import ru.hits.ai.application.enums.VideoJobStatus;
import ru.hits.ai.application.service.video.VideoGenerationSettings;
import ru.hits.ai.client.litellm.LiteLlmClient;
import ru.hits.ai.client.telegram.core.TelegramClient;
import ru.hits.ai.client.telegram.video.TelegramVideoSender;
import ru.hits.ai.domain.entity.video.VideoGenerationJob;
import ru.hits.ai.domain.repository.VideoGenerationJobRepository;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;

/**
 * Проверяет состояние задания генерации видео и доставляет готовый результат.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VideoGenerationExecutor {

    private static final int MAX_VIDEO_BYTES = 48 * 1024 * 1024;

    private final VideoGenerationJobRepository repository;
    private final VideoGenerationSettings settings;
    private final LiteLlmClient client;
    private final TelegramVideoSender sender;
    private final TelegramClient telegramClient;

    @Transactional
    public void execute(UUID id) {
        repository.findLockedById(id)
                .filter(job -> job.getStatus() == VideoJobStatus.PENDING && !job.getNextPollAt().isAfter(Instant.now()))
                .ifPresent(this::poll);
    }

    private void poll(VideoGenerationJob job) {
        Instant now = Instant.now();
        if (job.getDeliveryAttempts() >= settings.getMaxDeliveryAttempts()) {
            fail(job, "Видео создано, но его не удалось отправить в Telegram.");
            return;
        }
        if (now.isAfter(job.getCreatedAt().plus(settings.getMaxWait()))) {
            fail(job, "Истекло время ожидания видео. Повторная генерация автоматически не запускалась.");
            return;
        }
        job.setNextPollAt(now.plusSeconds(10));
        try {
            var response = client.getVideo(job.getProviderJobId());
            if (response == null || response.getStatus() == null) return;
            switch (response.getStatus()) {
                case "pending", "queued", "in_progress", "processing" -> { }
                case "completed" -> {
                    job.setDeliveryAttempts(job.getDeliveryAttempts() + 1);
                    String caption = "Видео готово. Задача: " + job.getId();
                    boolean delivered;
                    if (response.getUrls() != null && !response.getUrls().isEmpty()) {
                        URI url = URI.create(response.getUrls().getFirst());
                        delivered = "https".equalsIgnoreCase(url.getScheme()) && url.getUserInfo() == null
                                && sender.send(job.getChatId(), url.toString(), caption);
                    } else {
                        delivered = false;
                    }
                    if (!delivered) {
                        byte[] video = client.downloadVideo(job.getProviderJobId(), MAX_VIDEO_BYTES);
                        delivered = video != null && video.length >= 12 && video.length <= MAX_VIDEO_BYTES
                                && video[4] == 'f' && video[5] == 't' && video[6] == 'y' && video[7] == 'p'
                                && sender.send(job.getChatId(), video, caption);
                    }
                    if (delivered) {
                        job.setStatus(VideoJobStatus.DELIVERED);
                    } else if (job.getDeliveryAttempts() >= settings.getMaxDeliveryAttempts()) {
                        fail(job, "Видео создано, но его не удалось отправить в Telegram.");
                    } else {
                        job.setNextPollAt(now.plusSeconds(60));
                    }
                }
                case "failed", "cancelled", "expired" -> fail(job, "Провайдер завершил генерацию видео со статусом " + response.getStatus() + ".");
                default -> log.warn("Неизвестный статус задачи видео {}: {}", job.getId(), response.getStatus());
            }
        } catch (RestClientResponseException failure) {
            int status = failure.getStatusCode().value();
            log.warn("Ошибка проверки видео {}: HTTP {}", job.getId(), status);
            if (status == 401 || status == 403 || status == 410) {
                fail(job, "Видео недоступно: истёк срок хранения или нет доступа к задаче.");
            } else {
                job.setNextPollAt(now.plusSeconds(60));
            }
        } catch (RuntimeException failure) {
            log.warn("Ошибка обработки видео {}: {}", job.getId(), failure.getClass().getSimpleName());
            if (job.getDeliveryAttempts() >= settings.getMaxDeliveryAttempts()) {
                fail(job, "Видео создано, но его не удалось отправить в Telegram.");
            } else {
                job.setNextPollAt(now.plusSeconds(60));
            }
        }
    }

    private void fail(VideoGenerationJob job, String message) {
        job.setStatus(VideoJobStatus.FAILED).setErrorMessage(message);
        try {
            telegramClient.sendMessage(job.getChatId(), message + " Код задачи: " + job.getId());
        } catch (RuntimeException failure) {
            log.warn("Не удалось отправить уведомление о видео {}: {}", job.getId(), failure.getClass().getSimpleName());
        }
    }
}
