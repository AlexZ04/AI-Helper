package ru.hits.ai.application.service.memory;

import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Проверяет, можно ли сохранять предложенный текст в долговременной памяти.
 */
@Component
@RequiredArgsConstructor
public class MemoryContentPolicy {

    private static final List<String> SECRET_PROPERTIES = List.of(
            "ai-helper.telegram.agent-key", "ai-helper.telegram.bot-token",
            "ai-helper.litellm.master-key", "LLM_PROVIDER_API_KEY", "POSTGRES_PASSWORD"
    );

    private static final Pattern SECRET_PATTERN = Pattern.compile(
            "(?iuU)-----BEGIN [A-Z ]*PRIVATE KEY-----|\\bbearer\\s+[\\w./+=-]{8,}"
                    + "|\\b(?:sk-[\\w-]{12,}|gh[pousr]_[\\w]{12,}|github_pat_[\\w_]{12,}|AKIA[A-Z0-9]{16})"
                    + "|\\b\\d{6,}:[\\w-]{20,}"
                    + "|(?:https?|postgres(?:ql)?|mysql)://[^\\s/@:]+:[^\\s/@]+@"
                    + "|(?:\\b(?:password|passwd|pwd|secret|(?:api[ _-]?)?key|(?:access[ _-]?)?token|"
                    + "пароль|секрет|токен|api[ _-]?ключ|ключ доступа)\\s*(?:[:=]|—|–))"
    );

    private final Environment environment;

    public boolean containsSecret(String content) {
        return SECRET_PATTERN.matcher(content).find() || SECRET_PROPERTIES.stream()
                .map(environment::getProperty)
                .anyMatch(secret -> secret != null && !secret.isBlank()
                        && (secret.length() >= 8 ? content.contains(secret) : content.equals(secret)));
    }
}
