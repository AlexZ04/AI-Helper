package ru.hits.ai.agent.tool.video;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.video.VideoGenerationService;
import tools.jackson.databind.JsonNode;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * Возвращает состояние задания генерации видео по его идентификатору.
 */
@Component
@RequiredArgsConstructor
public class VideoStatusTool implements Tool {

    private final VideoGenerationService videoGenerationService;

    @Override
    public String getName() {
        return "video_status";
    }

    @Override
    public String getDescription() {
        return "Показывает состояние генерации видео текущего пользователя. Без job_id возвращает пять последних задач. "
                + "Проверяй состояние вместо повторного запуска видео.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of("job_id", Map.of("type", "string",
                "description", "Код задачи из результата video_generate.")), "additionalProperties", false);
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        if (context.getPlatform() != SessionPlatform.TELEGRAM || context.getPlatformUserId() == null) {
            return "Задачи генерации видео доступны из личного чата Telegram.";
        }
        try {
            var jobs = videoGenerationService.findJobs(context.getPlatformUserId(), arguments.path("job_id").asString(""));
            if (jobs.isEmpty()) return "Задачи генерации видео не найдены.";
            return jobs.stream().map(job -> job.getId() + " — " + switch (job.getStatus()) {
                case PENDING -> "генерация или доставка выполняется";
                case DELIVERED -> "видео отправлено";
                case FAILED -> "ошибка: " + job.getErrorMessage();
            }).collect(Collectors.joining("\n"));
        } catch (IllegalArgumentException failure) {
            return "Укажи корректный код задачи UUID.";
        }
    }
}
