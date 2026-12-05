package ru.hits.ai.application.processor.model;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.AiModel;
import ru.hits.ai.application.enums.ModelFamily;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.models.command.AgentCommandSelection;
import ru.hits.ai.application.processor.AgentCommandProcessor;
import ru.hits.ai.application.service.session.SessionService;
import ru.hits.ai.application.messages.AgentMessages;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Показывает семейства и модели для выбора и сохраняет модель для текущей сессии.
 */
@Service
@RequiredArgsConstructor
public class ChangeModelCommandProcessor implements AgentCommandProcessor {

    private static final String SELECT_MODEL = "model ";

    private final SessionService sessionService;

    @Override
    public AgentCommandResult process(SessionPlatform platform, String platformUserId, String arguments) {
        String option = arguments.strip().toLowerCase(Locale.ROOT);
        if (option.isEmpty()) {
            List<AgentCommandSelection> selections = Arrays.stream(ModelFamily.values())
                    .map(family -> new AgentCommandSelection(family.getLabel(), command().getValue() + " " + family.getKey()))
                    .toList();
            return new AgentCommandResult(AgentMessages.CHOOSE_MODEL_FAMILY, selections, null);
        }
        for (ModelFamily family : ModelFamily.values()) {
            if (family.getKey().equals(option)) {
                return listModels(family, sessionService.findActiveModel(platform, platformUserId));
            }
        }

        String alias = option.startsWith(SELECT_MODEL) ? option.substring(SELECT_MODEL.length()) : option;
        return AiModel.findByAlias(alias)
                .map(model -> {
                    sessionService.selectModel(platform, platformUserId, model);
                    return new AgentCommandResult(AgentMessages.MODEL_CHANGED.formatted(model.getLabel()));
                })
                .orElseGet(() -> new AgentCommandResult(AgentMessages.UNKNOWN_MODEL));
    }

    private AgentCommandResult listModels(ModelFamily family, String activeModel) {
        StringBuilder text = new StringBuilder(AgentMessages.CHOOSE_MODEL.formatted(family.getLabel()));
        List<AgentCommandSelection> selections = new ArrayList<>();
        for (AiModel model : AiModel.values()) {
            if (model.getFamily() != family) {
                continue;
            }
            text.append("\n\n").append(model.getLabel()).append(" - ").append(model.getDescription());
            if (model.getAlias().equals(activeModel)) {
                text.append(AgentMessages.CURRENT_MODEL_MARKER);
            }
            selections.add(new AgentCommandSelection(model.getLabel(), command().getValue() + " " + SELECT_MODEL + model.getAlias()));
        }
        selections.add(new AgentCommandSelection(AgentMessages.ALL_MODEL_FAMILIES, command().getValue()));
        return new AgentCommandResult(text.toString(), List.copyOf(selections), null);
    }

    @Override
    public AgentCommands command() {
        return AgentCommands.CHANGE_MODEL;
    }
}
