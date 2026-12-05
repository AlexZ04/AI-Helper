package ru.hits.ai.infrastructure.observability;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ru.hits.ai.client.litellm.LiteLlmClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Очищает тексты диалогов перед записью в трассировку.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TraceTextSanitizer {

    private static final Set<String> CATEGORIES = Set.of("PERSON", "CONTACT", "ADDRESS", "IDENTIFIER",
            "FINANCIAL", "CREDENTIAL", "HEALTH", "PRIVATE");
    private static final String OMITTED = "[ТЕКСТ СКРЫТ: МАСКИРОВАНИЕ НЕДОСТУПНО]";

    private final LiteLlmClient client;
    private final ObjectMapper objectMapper;
    private final LogSanitizationSettings settings;
    private final TelemetryPrivacyService privacy;

    public Optional<SanitizedTurn> sanitize(String input, String output) {
        if (!settings.isEnabled()) return Optional.empty();
        try {
            String safeInput = prepare(input);
            String safeOutput = prepare(output);
            String payload = objectMapper.writeValueAsString(Map.of("input", safeInput, "output", safeOutput));
            Optional<String> reply = client.redactLogTexts(settings.getModel(), settings.getSystemPrompt(), payload,
                    settings.getMaxOutputTokens());
            if (reply.isEmpty()) return Optional.of(omitted());
            JsonNode result = objectMapper.readTree(reply.get());
            if (result == null || !result.isObject() || result.size() != 2) return Optional.of(omitted());
            JsonNode inputRedactions = result.path("input");
            JsonNode outputRedactions = result.path("output");
            if (!inputRedactions.isArray() || !outputRedactions.isArray()
                    || inputRedactions.size() + outputRedactions.size() > settings.getMaxRedactions()) return Optional.of(omitted());
            List<JsonNode> entries = new ArrayList<>();
            for (JsonNode entry : inputRedactions) {
                if (!valid(entry, safeInput)) return Optional.of(omitted());
                entries.add(entry);
            }
            for (JsonNode entry : outputRedactions) {
                if (!valid(entry, safeOutput)) return Optional.of(omitted());
                entries.add(entry);
            }
            entries.sort(Comparator.comparingInt((JsonNode entry) -> entry.path("text").asString().length()).reversed());
            for (JsonNode entry : entries) {
                String value = entry.path("text").asString();
                String replacement = "[" + entry.path("category").asString() + "]";
                safeInput = safeInput.replace(value, replacement);
                safeOutput = safeOutput.replace(value, replacement);
            }
            return Optional.of(new SanitizedTurn(privacy.maskKnownValues(safeInput), privacy.maskKnownValues(safeOutput),
                    "sanitized", entries.size()));
        } catch (RuntimeException failure) {
            log.atWarn().addKeyValue("event", "telemetry.sanitization_unavailable")
                    .addKeyValue("error_type", failure.getClass().getSimpleName()).log("Текст исключён из телеметрии");
            return Optional.of(omitted());
        }
    }

    private boolean valid(JsonNode entry, String source) {
        if (!entry.isObject() || entry.size() != 2
                || !entry.path("text").isString() || !entry.path("category").isString()) return false;
        String text = entry.path("text").asString();
        if (text.isBlank() || !CATEGORIES.contains(entry.path("category").asString())) return false;
        return source.contains(text);
    }

    private String prepare(String text) {
        String masked = privacy.maskKnownValues(text == null ? "" : text);
        if (masked.length() <= settings.getMaxCharactersPerField()) return masked;
        int end = settings.getMaxCharactersPerField();
        if (Character.isHighSurrogate(masked.charAt(end - 1))) end--;
        return masked.substring(0, end) + " [TRUNCATED]";
    }

    private SanitizedTurn omitted() {
        return new SanitizedTurn(OMITTED, OMITTED, "omitted", 0);
    }
}
