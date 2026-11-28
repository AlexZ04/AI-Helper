package ru.hits.ai.application.models.session;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.tool.ToolExecutionContext;

import java.util.UUID;

@Getter
@RequiredArgsConstructor
public class SessionContext {

    private final UUID sessionId;
    private final SessionHistory history;
    private final ChatMessageRequest userMessage;
    private final ToolExecutionContext toolContext;
}
