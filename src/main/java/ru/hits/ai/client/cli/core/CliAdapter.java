package ru.hits.ai.client.cli.core;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AiModel;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.models.command.AgentCommandSelection;
import ru.hits.ai.application.service.command.AgentCommandService;
import ru.hits.ai.application.service.github.GitHubSetupService;
import ru.hits.ai.application.service.session.SessionService;
import ru.hits.ai.client.cli.settings.CliMessages;
import ru.hits.ai.client.cli.settings.CliSettings;
import ru.hits.ai.client.telegram.settings.TelegramMessages;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class CliAdapter {

    private static final Pattern OPTION_NUMBER = Pattern.compile("[1-9][0-9]{0,2}");

    private final AgentCommandService agentCommandService;
    private final CliMessageService messageService;
    private final SessionService sessionService;
    private final GitHubSetupService gitHubSetupService;

    private List<AgentCommandSelection> options = List.of();

    public void handle(CliTerminal terminal, String input) {
        String text = input.strip();
        Optional<String> intercepted = gitHubSetupService.intercept(SessionPlatform.CLI, CliSettings.USER_ID, text);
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
            messageService.respond(terminal, text);
        }
    }

    public String describeSession() {
        String alias = sessionService.findActiveModel(SessionPlatform.CLI, CliSettings.USER_ID);
        String model = AiModel.findByAlias(alias).map(AiModel::getLabel).orElse(alias);
        return sessionService.findActiveSession(SessionPlatform.CLI, CliSettings.USER_ID)
                .map(session -> CliMessages.SESSION_STATUS.formatted(session.getTitle(), model))
                .orElse(CliMessages.EMPTY_SESSION_STATUS.formatted(model));
    }

    private void selectOption(CliTerminal terminal, List<AgentCommandSelection> pending, String text) {
        int number = Integer.parseInt(text);
        if (number > pending.size()) {
            options = pending;
            terminal.println(CliMessages.NO_OPTION.formatted(text));
            return;
        }
        respondToCommand(terminal, pending.get(number - 1).getCommand());
    }

    private void respondToCommand(CliTerminal terminal, String input) {
        String before = describeSession();
        AgentCommandResult result = agentCommandService.processCommand(input, SessionPlatform.CLI, CliSettings.USER_ID);

        List<AgentCommandSelection> selections = new ArrayList<>(result.getSelections());
        if (result.getNextPageCommand() != null) {
            selections.add(new AgentCommandSelection(TelegramMessages.MORE_SESSIONS, result.getNextPageCommand()));
        }
        options = List.copyOf(selections);

        terminal.println(result.getText());
        if (!selections.isEmpty()) {
            StringBuilder hint = new StringBuilder(CliMessages.CHOOSE_OPTION);
            for (int index = 0; index < selections.size(); index++) {
                hint.append("\n  ").append(index + 1).append(". ").append(selections.get(index).getLabel());
            }
            terminal.println(hint.toString());
        }

        String after = describeSession();
        if (!before.equals(after)) {
            terminal.println(after);
        }
    }
}
