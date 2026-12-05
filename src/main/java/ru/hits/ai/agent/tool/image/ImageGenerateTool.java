package ru.hits.ai.agent.tool.image;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.image.ImageGenerationService;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Позволяет агенту создать изображение по текстовому описанию и приложить его к ответу.
 */
@Component
@RequiredArgsConstructor
public class ImageGenerateTool implements Tool {

    private static final List<String> SIZES = List.of("1024x1024", "1536x1024", "1024x1536");
    private static final int MAX_PROMPT_LENGTH = 4000;
    private static final int MAX_IMAGES_PER_REQUEST = 3;

    private final ImageGenerationService imageGenerationService;

    @Override
    public String getName() {
        return "image_generate";
    }

    @Override
    public String getDescription() {
        return "Создаёт одно изображение по подробному текстовому описанию и прикладывает его к ответу. "
                + "Вызывай по явной просьбе нарисовать или сгенерировать картинку. Для анализа готового фото этот инструмент не нужен. "
                + "Не повторяй успешный вызов без просьбы пользователя создать ещё одно изображение.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object",
                "properties", Map.of(
                        "prompt", Map.of("type", "string", "maxLength", MAX_PROMPT_LENGTH,
                                "description", "Описание изображения: сюжет, стиль, композиция, цвета и точные надписи, если они нужны."),
                        "size", Map.of("type", "string", "enum", SIZES, "default", "1024x1024",
                                "description", "Квадратный, горизонтальный или вертикальный формат.")),
                "required", List.of("prompt"),
                "additionalProperties", false);
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        JsonNode prompt = arguments.path("prompt");
        if (!prompt.isString() || prompt.asString().isBlank() || prompt.asString().length() > MAX_PROMPT_LENGTH) {
            return "Укажите описание изображения длиной от 1 до " + MAX_PROMPT_LENGTH + " символов.";
        }
        String size = arguments.has("size") ? arguments.path("size").asString("") : SIZES.getFirst();
        if (!SIZES.contains(size)) {
            return "Выберите формат: " + String.join(", ", SIZES) + ".";
        }
        if (context.getGeneratedImages().size() >= MAX_IMAGES_PER_REQUEST) {
            return "За один запрос можно создать не больше " + MAX_IMAGES_PER_REQUEST + " изображений.";
        }
        try {
            var image = imageGenerationService.generate(prompt.asString().strip(), size);
            context.addGeneratedImage(image);
            return "Изображение создано и будет приложено к ответу пользователю. "
                    + "Не создавай его повторно. Описание: " + prompt.asString().strip();
        } catch (IOException failure) {
            context.completeRequest(failure.getMessage());
            return failure.getMessage();
        }
    }
}
