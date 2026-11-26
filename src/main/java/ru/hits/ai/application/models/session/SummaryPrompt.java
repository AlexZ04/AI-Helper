package ru.hits.ai.application.models.session;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.domain.entity.session.SessionMessage;

import java.util.List;

@Getter
@RequiredArgsConstructor
public class SummaryPrompt {

    private final List<ChatMessageRequest> messages;
    private final int inputTokens;
    private final SessionMessage lastMessage;
}
