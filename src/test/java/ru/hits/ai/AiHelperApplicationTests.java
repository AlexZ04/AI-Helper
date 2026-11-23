package ru.hits.ai;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "LITELLM_MASTER_KEY=test-only"
})
class AiHelperApplicationTests {

	@Test
	void contextLoads() {
	}
}
