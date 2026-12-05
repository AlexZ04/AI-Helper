package ru.hits.ai.application.service.session;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import ru.hits.ai.application.event.SessionContextCheckRequested;
import ru.hits.ai.application.service.tool.ToolExecutorService;

/**
 * Запускает проверку размера контекста и сжатие истории по событию сессии.
 */
@Component
@RequiredArgsConstructor
public class SessionContextCompactionListener {

    private final ContextService contextService;
    private final ToolExecutorService toolExecutorService;

    @Async
    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void checkContext(SessionContextCheckRequested event) {
        contextService.compactAfterTurn(event.getSessionId(), toolExecutorService.getToolDefinitions());
    }
}
