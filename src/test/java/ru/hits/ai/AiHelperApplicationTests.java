package ru.hits.ai;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import ru.hits.ai.client.telegram.core.TelegramLongPoll;
import ru.hits.ai.client.telegram.service.TelegramAccessService;

@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "spring.liquibase.enabled=false",
        "ai-helper.telegram.bot-token=123456:test-token",
        "ai-helper.telegram.agent-key=test-only",
        "LITELLM_MASTER_KEY=test-only"
})
class AiHelperApplicationTests {

    @MockitoBean
    private TelegramAccessService telegramAccessService;

    @MockitoBean
    private TelegramLongPoll telegramLongPoll;

    @Test
    void contextLoads() {
    }
}
