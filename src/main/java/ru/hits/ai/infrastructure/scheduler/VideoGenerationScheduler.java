package ru.hits.ai.infrastructure.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;
import ru.hits.ai.application.enums.VideoJobStatus;
import ru.hits.ai.domain.repository.VideoGenerationJobRepository;

import java.time.Instant;

/**
 * Периодически выбирает задания генерации видео для проверки статуса.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "ai-helper.scheduler", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class VideoGenerationScheduler {

    private final VideoGenerationJobRepository repository;
    private final VideoGenerationExecutor executor;

    @Bean
    public ThreadPoolTaskScheduler taskScheduler() {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("task-scheduling-");
        return scheduler;
    }

    @Bean
    public ThreadPoolTaskScheduler videoTaskScheduler() {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("video-generation-");
        return scheduler;
    }

    @Scheduled(fixedDelayString = "${ai-helper.video-generation.poll-delay}", scheduler = "videoTaskScheduler")
    public void poll() {
        var jobs = repository.findByStatusAndNextPollAtLessThanEqualOrderByNextPollAtAsc(
                VideoJobStatus.PENDING, Instant.now(), PageRequest.ofSize(10));
        for (var job : jobs) {
            try {
                executor.execute(job.getId());
            } catch (RuntimeException failure) {
                log.warn("Ошибка проверки задачи видео {}: {}", job.getId(), failure.getClass().getSimpleName());
            }
        }
    }
}
