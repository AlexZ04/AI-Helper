package ru.hits.ai.application.service.session;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;
import ru.hits.ai.application.enums.MessageRole;
import ru.hits.ai.application.event.FirstSessionMessageSaved;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.litellm.ChatMessageResponse;
import ru.hits.ai.application.utils.AgentMessageUtils;

import java.util.List;

/**
 * Формирует заголовок диалога по первому сообщению пользователя.
 */
@Service
@RequiredArgsConstructor
public class SessionTitleService {

    private static final int MAX_TITLE_LENGTH = 255;

    private final SessionService sessionService;
    private final ContextService contextService;

    @Value("${ai-helper.litellm.model}")
    private String titleModel;

    @Value("${ai-helper.agent.session-title-prompt}")
    private String titlePrompt;

    @Async
    @TransactionalEventListener
    public void generateTitle(FirstSessionMessageSaved event) {
        List<ChatMessageRequest> messages = List.of(
                AgentMessageUtils.createMessage(MessageRole.SYSTEM.toApiValue(), titlePrompt),
                AgentMessageUtils.createMessage(MessageRole.USER.toApiValue(), event.getMessage())
        );

        contextService.requestWithinBudget(titleModel, messages)
                .map(ChatMessageResponse::getContent)
                .flatMap(content -> content.lines()
                        .map(line -> line.replaceAll("\\p{Cntrl}", " ").strip())
                        .filter(StringUtils::hasText)
                        .findFirst())
                .filter(title -> title.length() <= MAX_TITLE_LENGTH)
                .ifPresent(title -> sessionService.updateTitleIfDefault(event.getSessionId(), title));
    }
}
