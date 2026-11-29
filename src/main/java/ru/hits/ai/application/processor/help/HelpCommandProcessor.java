package ru.hits.ai.application.processor.help;

import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.processor.AgentCommandProcessor;
import ru.hits.ai.client.telegram.settings.TelegramMessages;

import java.util.Arrays;
import java.util.stream.Collectors;

@Service
public class HelpCommandProcessor implements AgentCommandProcessor {

    @Override
    public AgentCommandResult process(SessionPlatform platform, String platformUserId, String arguments) {
        String text = Arrays.stream(AgentCommands.values())
                .map(command -> command.getValue() + " - " + command.getDescription())
                .collect(Collectors.joining("\n", TelegramMessages.COMMANDS_HEADER, ""));
        return new AgentCommandResult(text + "\n\nМожно отправить фото или файл PNG/JPEG до 10 МБ и 20 мегапикселей. "
                + "В подписи напиши вопрос; без подписи я опишу изображение.");
    }

    @Override
    public AgentCommands command() {
        return AgentCommands.HELP;
    }
}
