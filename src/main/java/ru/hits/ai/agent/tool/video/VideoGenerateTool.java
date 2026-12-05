package ru.hits.ai.agent.tool.video;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.video.VideoGenerationService;
import ru.hits.ai.application.service.video.VideoGenerationSettings;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Позволяет агенту запустить генерацию видео по описанию.
 */
@Component
@RequiredArgsConstructor
public class VideoGenerateTool implements Tool {

    private static final int MAX_PROMPT_LENGTH = 4000;

    private final VideoGenerationService videoGenerationService;
    private final VideoGenerationSettings settings;

    @Override
    public String getName() {
        return "video_generate";
    }

    @Override
    public String getDescription() {
        return "Запускает фоновую генерацию видео по текстовому описанию. Готовый ролик автоматически придёт в Telegram. "
                + "Вызывай только по явной просьбе создать видео. Не повторяй запуск одной задачи. "
                + "Для проверки уже запущенной генерации используй video_status. Звук включай только по просьбе пользователя.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object", "properties", Map.of(
                        "prompt", Map.of("type", "string", "maxLength", MAX_PROMPT_LENGTH,
                                "description", "Описание сцены, движения объектов, камеры и стиля видео."),
                        "duration", Map.of("type", "integer", "enum", settings.getDurations(), "default", settings.getDefaultDuration()),
                        "aspect_ratio", Map.of("type", "string", "enum", settings.getAspectRatios(), "default", settings.getAspectRatios().getFirst()),
                        "audio", Map.of("type", "boolean", "default", false)),
                "required", List.of("prompt"), "additionalProperties", false);
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        if (context.getPlatform() != SessionPlatform.TELEGRAM || context.getPlatformUserId() == null) {
            return "Генерация видео доступна из личного чата Telegram.";
        }
        JsonNode prompt = arguments.path("prompt");
        if (!prompt.isString() || prompt.asString().isBlank() || prompt.asString().length() > MAX_PROMPT_LENGTH) {
            return "Укажи описание видео длиной от 1 до " + MAX_PROMPT_LENGTH + " символов.";
        }
        int duration = arguments.has("duration") ? arguments.path("duration").asInt(-1) : settings.getDefaultDuration();
        String aspectRatio = arguments.has("aspect_ratio") ? arguments.path("aspect_ratio").asString("") : settings.getAspectRatios().getFirst();
        if (!settings.getDurations().contains(duration) || !settings.getAspectRatios().contains(aspectRatio)) {
            return "Выбери допустимую длительность " + settings.getDurations() + " и формат " + settings.getAspectRatios() + ".";
        }
        if (arguments.has("audio") && !arguments.path("audio").isBoolean()) return "Параметр audio должен быть логическим значением.";
        try {
            var job = videoGenerationService.submit(context.getSessionId(), context.getPlatformUserId(),
                    prompt.asString().strip(), duration, aspectRatio, arguments.path("audio").asBoolean(false));
            String answer = "Задача генерации видео принята. Готовый ролик пришлю сюда автоматически. Код задачи: " + job.getId();
            context.completeRequest(answer);
            return answer;
        } catch (IOException failure) {
            context.completeRequest(failure.getMessage());
            return failure.getMessage();
        }
    }
}
