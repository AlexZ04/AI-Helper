package ru.hits.ai.infrastructure.scheduler;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import ru.hits.ai.application.enums.MessageRole;
import ru.hits.ai.application.enums.ReminderContentType;
import ru.hits.ai.application.models.litellm.ChatMessageResponse;
import ru.hits.ai.application.service.session.ContextTokenEstimator;
import ru.hits.ai.application.utils.AgentMessageUtils;
import ru.hits.ai.application.utils.TextUtility;
import ru.hits.ai.domain.entity.scheduler.ScheduledEvent;
import ru.hits.ai.infrastructure.litellm.LiteLlmClient;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class ReminderContentGenerator {

    private static final int GENERATED_TEXT_LIMIT = 2500;

    private final LiteLlmClient client;
    private final ContextTokenEstimator tokenEstimator;

    @Value("${ai-helper.scheduler.content-model}")
    private String model;

    @Value("${ai-helper.scheduler.content-max-output-tokens}")
    private int maxOutputTokens;

    @Value("${ai-helper.scheduler.content-system-prompt}")
    private String systemPrompt;

    public Optional<String> generateTextToRemind(ScheduledEvent event) {
        if (event.getContentType() == ReminderContentType.TEXT) {
            return Optional.of(event.getText());
        }

        var messages = List.of(
                AgentMessageUtils.createMessage(MessageRole.SYSTEM.toApiValue(), systemPrompt),
                AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(), event.getPrompt()));
        int inputTokens = tokenEstimator.estimateContextTokens(model, messages, List.of());

        return client.request(model, messages, List.of(), maxOutputTokens, inputTokens)
                .map(ChatMessageResponse::getContent)
                .filter(StringUtils::hasText)
                .map(text -> TextUtility.limitText(text.strip(), GENERATED_TEXT_LIMIT, "…"))
                .map(text -> event.getContentType() == ReminderContentType.TEXT_AND_PROMPT
                        ? event.getText() + "\n\n" + text : text);
    }
}
