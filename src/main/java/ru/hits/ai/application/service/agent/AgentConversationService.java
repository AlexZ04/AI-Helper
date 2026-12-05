package ru.hits.ai.application.service.agent;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.agent.Agent;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.agent.AgentResponse;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.service.session.SessionService;

import java.util.function.Consumer;

/**
 * Находит или создаёт активную сессию пользователя и передаёт его сообщение агенту.
 */
@Service
@RequiredArgsConstructor
public class AgentConversationService {

    private final SessionService sessions;
    private final Agent agent;

    public AgentResponse respond(SessionPlatform platform, String userId, ChatMessageRequest input,
                                 Consumer<String> progress) {
        var sessionId = sessions.getOrCreateActiveSession(platform, userId);
        return agent.respondWithNotifications(sessionId, input, platform, userId, progress);
    }
}
