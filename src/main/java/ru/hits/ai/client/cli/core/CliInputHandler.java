package ru.hits.ai.client.cli.core;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.models.command.AgentCommandSelection;
import ru.hits.ai.application.service.command.AgentCommandService;
import ru.hits.ai.application.service.github.GitHubSetupService;
import ru.hits.ai.client.cli.conversation.CliConversationService;
import ru.hits.ai.client.cli.conversation.CliSessionService;
import ru.hits.ai.client.cli.conversation.CliTelegramVerificationHandler;
import ru.hits.ai.client.cli.settings.CliMessages;
import ru.hits.ai.application.messages.AgentMessages;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Направляет ввод CLI в обработчик команды, выбора пункта или диалога с агентом.
 */
@Service
@RequiredArgsConstructor
public class CliInputHandler {

    private static final Pattern OPTION_NUMBER = Pattern.compile("[1-9][0-9]{0,2}");

    private final AgentCommandService agentCommandService;
    private final CliConversationService conversationService;
    private final CliSessionService sessions;
    private final GitHubSetupService gitHubSetupService;
    private final CliTelegramVerificationHandler telegramVerification;

    private List<AgentCommandSelection> options = List.of();

    void resetOptions() {
        options = List.of();
    }

    public void handle(CliConnectionService terminal, String input) {
        String text = input.strip();
        if (CliMessages.VERIFY_TELEGRAM_COMMAND.equals(text)) {
            options = List.of();
            telegramVerification.verify(terminal);
            return;
        }
        Optional<String> intercepted = gitHubSetupService.intercept(SessionPlatform.CLI, CliSessionService.LOCAL_USER_ID, text);
        if (intercepted.isPresent()) {
            terminal.println(intercepted.get());
            return;
        }
        List<AgentCommandSelection> pending = options;
        options = List.of();
        if (text.startsWith("/")) {
            respondToCommand(terminal, text);
        } else if (!pending.isEmpty() && OPTION_NUMBER.matcher(text).matches()) {
            selectOption(terminal, pending, text);
        } else {
            conversationService.respond(terminal, text);
        }
    }

    private void selectOption(CliConnectionService terminal, List<AgentCommandSelection> pending, String text) {
        int number = Integer.parseInt(text);
        if (number > pending.size()) {
            options = pending;
            terminal.println(CliMessages.NO_OPTION.formatted(text));
            return;
        }
        respondToCommand(terminal, pending.get(number - 1).getCommand());
    }

    private void respondToCommand(CliConnectionService terminal, String input) {
        String before = sessions.describeActiveSession();
        AgentCommandResult result = agentCommandService.processCommand(input, SessionPlatform.CLI, CliSessionService.LOCAL_USER_ID);

        List<AgentCommandSelection> selections = new ArrayList<>(result.getSelections());
        if (result.getNextPageCommand() != null) {
            selections.add(new AgentCommandSelection(AgentMessages.MORE_SESSIONS, result.getNextPageCommand()));
        }
        options = List.copyOf(selections);

        String reply = result.getText();
        if (AgentCommands.HELP.getValue().equals(input.split("\\s+", 2)[0])) {
            reply += "\n" + CliMessages.EXIT_COMMAND + " - " + CliMessages.EXIT_DESCRIPTION
                    + "\n" + CliMessages.VERIFY_TELEGRAM_COMMAND + " - " + CliMessages.VERIFY_TELEGRAM_DESCRIPTION
                    + "\n\n" + CliMessages.HELP_ATTACHMENTS;
        }
        terminal.println(reply);
        if (!selections.isEmpty()) {
            StringBuilder hint = new StringBuilder(CliMessages.CHOOSE_OPTION);
            for (int index = 0; index < selections.size(); index++) {
                hint.append("\n  ").append(index + 1).append(". ").append(selections.get(index).getLabel());
            }
            terminal.println(hint.toString());
        }

        String after = sessions.describeActiveSession();
        if (!before.equals(after)) {
            terminal.println(after);
        }
    }
}
