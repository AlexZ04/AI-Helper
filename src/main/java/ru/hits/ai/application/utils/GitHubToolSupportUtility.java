package ru.hits.ai.application.utils;

import lombok.experimental.UtilityClass;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Locale;

@UtilityClass
public class GitHubToolSupportUtility {

    public final List<String> STATES = List.of("open", "closed", "all");

    public String readRepository(JsonNode arguments) {
        String repository = arguments.path("repo").asString("").strip();
        if (!StringUtils.hasText(repository) || repository.length() > 140) {
            throw new IllegalArgumentException("Укажите репозиторий в формате owner/name.");
        }
        return repository;
    }

    public String readOwner(JsonNode arguments) {
        String owner = arguments.path("owner").asString("").strip();
        if (owner.length() > 100) {
            throw new IllegalArgumentException("Имя владельца слишком длинное.");
        }
        return owner.isEmpty() ? null : owner;
    }

    public String readState(JsonNode arguments) {
        JsonNode state = arguments.path("state");
        if (state.isMissingNode()) {
            return "open";
        }
        if (!state.isString() || !STATES.contains(state.asString().toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Укажите состояние open, closed или all.");
        }
        return state.asString().toLowerCase(Locale.ROOT);
    }

    public int readLimit(JsonNode arguments, int defaultValue, int maxValue) {
        JsonNode limit = arguments.path("limit");
        if (limit.isMissingNode()) {
            return defaultValue;
        }
        if (!limit.isIntegralNumber() || !limit.canConvertToInt() || limit.asInt() < 1 || limit.asInt() > maxValue) {
            throw new IllegalArgumentException("Количество результатов должно быть целым числом от 1 до " + maxValue + ".");
        }
        return limit.asInt();
    }

    public Integer readIssueNumber(JsonNode arguments) {
        JsonNode number = arguments.path("number");
        if (number.isMissingNode()) {
            return null;
        }
        if (!number.isIntegralNumber() || !number.canConvertToInt() || number.asInt() < 1) {
            throw new IllegalArgumentException("Номер issue должен быть положительным целым числом.");
        }
        return number.asInt();
    }
}
