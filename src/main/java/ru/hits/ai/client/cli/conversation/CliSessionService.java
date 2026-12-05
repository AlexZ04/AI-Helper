package ru.hits.ai.client.cli.conversation;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AiModel;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.service.session.SessionService;
import ru.hits.ai.client.cli.settings.CliMessages;

/**
 * Выбирает активный диалог для CLI и показывает сведения о нём.
 */
@Service
@RequiredArgsConstructor
public class CliSessionService {

    public static final String LOCAL_USER_ID = "local";

    private final SessionService sessions;

    public void activateLatestSession() {
        sessions.activateLatestSession(SessionPlatform.CLI, LOCAL_USER_ID);
    }

    public String describeActiveSession() {
        String alias = sessions.findActiveModel(SessionPlatform.CLI, LOCAL_USER_ID);
        String model = AiModel.findByAlias(alias).map(AiModel::getLabel).orElse(alias);
        return sessions.findActiveSession(SessionPlatform.CLI, LOCAL_USER_ID)
                .map(session -> CliMessages.SESSION_STATUS.formatted(session.getTitle(), model))
                .orElse(CliMessages.EMPTY_SESSION_STATUS.formatted(model));
    }
}
