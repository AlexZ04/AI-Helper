package ru.hits.ai.client.cli.core;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jline.reader.EndOfFileException;
import org.jline.reader.UserInterruptException;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;
import ru.hits.ai.application.service.scheduler.ReminderRecipientService;
import ru.hits.ai.client.cli.conversation.CliSessionService;
import ru.hits.ai.client.cli.settings.CliMessages;
import ru.hits.ai.client.cli.terminal.CliTerminal;
import ru.hits.ai.client.cli.terminal.CliTerminalFactory;
import ru.hits.ai.application.messages.AgentMessages;

import java.util.Locale;

/**
 * Запускает интерактивный цикл CLI при старте приложения.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "ai-helper.cli", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class CliApplicationRunner implements ApplicationRunner {

    private final CliTerminalFactory terminalFactory;
    private final CliInputHandler inputHandler;
    private final CliSessionService sessions;
    private final ReminderRecipientService reminderRecipientService;
    private final ApplicationContext context;

    @Override
    public void run(ApplicationArguments args) {
        try (CliTerminal terminal = terminalFactory.open()) {
            printBanner(terminal);
            while (true) {
                String input;
                try {
                    input = terminal.readLine();
                } catch (EndOfFileException | UserInterruptException failure) {
                    break;
                }

                if (input == null || input.isBlank()) {
                    continue;
                }
                String text = input.strip();
                if (CliMessages.EXIT_COMMANDS.contains(text.toLowerCase(Locale.ROOT))) {
                    break;
                }
                try {
                    inputHandler.handle(terminal, text);
                } catch (RuntimeException failure) {
                    log.warn("Ошибка обработки ввода CLI: {}", failure.getClass().getSimpleName());
                    terminal.println(AgentMessages.AGENT_UNAVAILABLE);
                }
            }
        }
        System.exit(SpringApplication.exit(context));
    }

    private void printBanner(CliTerminal terminal) {
        terminal.println(CliMessages.BANNER);
        sessions.activateLatestSession();
        terminal.println(sessions.describeActiveSession());
        terminal.println(reminderRecipientService.findOwnerTelegramUserId().isPresent()
                ? CliMessages.REMINDERS_TO_TELEGRAM : CliMessages.REMINDERS_UNAVAILABLE);
        terminal.println(CliMessages.HINT);
    }
}
