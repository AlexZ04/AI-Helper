package ru.hits.ai.application.models.session;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;

import java.util.List;

@Getter
@RequiredArgsConstructor
public class SessionContext {

    private final String modelAlias;
    private final List<ChatMessageRequest> messages;
    private final int storedMessageCount;
    private final ChatMessageRequest userMessage;
}
