package ru.hits.ai.application.processor.model;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.AiModel;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.processor.AgentCommandProcessor;
import ru.hits.ai.application.service.session.SessionService;
import ru.hits.ai.application.messages.AgentMessages;

/**
 * Показывает, какая модель выбрана для текущей сессии.
 */
@Service
@RequiredArgsConstructor
public class CurrentModelCommandProcessor implements AgentCommandProcessor {

    private final SessionService sessionService;

    @Override
    public AgentCommandResult process(SessionPlatform platform, String platformUserId, String arguments) {
        String alias = sessionService.findActiveModel(platform, platformUserId);
        String model = AiModel.findByAlias(alias)
                .map(option -> option.getLabel() + " - " + option.getDescription())
                .orElse(alias);
        return new AgentCommandResult(AgentMessages.CURRENT_MODEL.formatted(model));
    }

    @Override
    public AgentCommands command() {
        return AgentCommands.CURRENT_MODEL;
    }
}
