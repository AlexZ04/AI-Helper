package ru.hits.ai.agent.tool.audio;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.audio.SpeechGenerationService;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Преобразует текст в аудио для отправки пользователю.
 */
@Component
@RequiredArgsConstructor
public class SpeechGenerateTool implements Tool {

    private final SpeechGenerationService speechGenerationService;

    @Value("${ai-helper.speech-generation.max-text-length}")
    private int maxTextLength;

    @Override
    public String getName() {
        return "speech_generate";
    }

    @Override
    public String getDescription() {
        return "Озвучивает текст бесплатной моделью и прикладывает голосовое сообщение к ответу в Telegram. "
                + "Вызывай только по просьбе озвучить текст или ответить голосом. "
                + "Передавай готовый текст для произнесения без Markdown. Не повторяй успешный вызов в рамках одного запроса.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of("type", "object",
                "properties", Map.of("text", Map.of("type", "string", "maxLength", maxTextLength,
                        "description", "Точный текст для озвучивания. Сохраняй язык пользователя.")),
                "required", List.of("text"),
                "additionalProperties", false);
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        JsonNode text = arguments.path("text");
        if (!text.isString() || text.asString().isBlank() || text.asString().length() > maxTextLength) {
            return "Укажи текст озвучки длиной от 1 до " + maxTextLength + " символов.";
        }
        if (!context.getGeneratedSpeech().isEmpty()) {
            return "Голосовое сообщение уже создано и будет приложено к ответу. Не создавай его повторно.";
        }
        try {
            var speech = speechGenerationService.generate(text.asString().strip());
            context.addGeneratedSpeech(speech);
            return "Голосовое сообщение создано и будет приложено к ответу. Не повторяй генерацию. Текст озвучки: " + speech.getText();
        } catch (IOException failure) {
            context.completeRequest(failure.getMessage());
            return failure.getMessage();
        }
    }
}
