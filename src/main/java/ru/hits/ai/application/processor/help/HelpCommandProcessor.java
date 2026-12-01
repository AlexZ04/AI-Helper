package ru.hits.ai.application.processor.help;

import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.processor.AgentCommandProcessor;
import ru.hits.ai.client.cli.settings.CliMessages;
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
        if (platform == SessionPlatform.CLI) {
            text += "\n" + CliMessages.EXIT_COMMAND + " - " + CliMessages.EXIT_DESCRIPTION;
        }
        String attachments = platform == SessionPlatform.CLI
                ? "Чтобы приложить изображение PNG/JPEG до 10 МБ и 20 мегапикселей, укажите путь к файлу через @, "
                + "например @C:\\shots\\diagram.png или @\"C:\\Мои документы\\diagram.png\". Путь с пробелами заключайте в кавычки."
                : "Можно отправить фото или файл PNG/JPEG до 10 МБ и 20 мегапикселей. "
                + "В подписи напиши вопрос; без подписи я опишу изображение.";
        return new AgentCommandResult(text + "\n\n" + attachments);
    }

    @Override
    public AgentCommands command() {
        return AgentCommands.HELP;
    }
}
