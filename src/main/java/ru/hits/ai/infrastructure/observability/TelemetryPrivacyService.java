package ru.hits.ai.infrastructure.observability;

import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Маскирует чувствительные значения и создаёт псевдонимы пользователей для телеметрии.
 */
@Service
@RequiredArgsConstructor
public class TelemetryPrivacyService {

    private static final List<String> SECRET_PROPERTIES = List.of("LITELLM_MASTER_KEY", "LITELLM_API_KEY",
            "LITELLM_SALT_KEY", "LITELLM_UI_PASSWORD", "LLM_PROVIDER_API_KEY", "TELEGRAM_BOT_TOKEN",
            "AGENT_ACCESS_KEY", "YANDEX_SMART_HOME_TOKEN", "REEF_API_KEY", "POSTGRES_PASSWORD", "GITHUB_TOKEN");
    private static final Pattern BEARER = Pattern.compile("(?i)\\bBearer\\s+[^\\s\"'<>]+");
    private static final Pattern EMAIL = Pattern.compile("[\\p{L}\\p{N}._%+-]+@[\\p{L}\\p{N}.-]+\\.[\\p{L}]{2,}");
    private static final Pattern PHONE = Pattern.compile("(?<![\\p{L}\\p{N}])\\+?\\d[\\d ()-]{8,}\\d(?![\\p{L}\\p{N}])");

    private final Environment environment;

    public String maskKnownValues(String text) {
        String masked = text;
        for (String property : SECRET_PROPERTIES) {
            String secret = environment.getProperty(property);
            if (secret != null && secret.length() >= 4) masked = masked.replace(secret, "[SECRET]");
        }
        masked = BEARER.matcher(masked).replaceAll("Bearer [SECRET]");
        masked = EMAIL.matcher(masked).replaceAll("[EMAIL]");
        return PHONE.matcher(masked).replaceAll("[NUMBER]");
    }

    public String userAlias(String platform, String userId) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            byte[] key = environment.getRequiredProperty("LITELLM_SALT_KEY").getBytes(StandardCharsets.UTF_8);
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            byte[] digest = mac.doFinal((platform + ":" + userId).getBytes(StandardCharsets.UTF_8));
            return "user_" + HexFormat.of().formatHex(digest, 0, 12);
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Не удалось сформировать идентификатор телеметрии");
        }
    }
}
