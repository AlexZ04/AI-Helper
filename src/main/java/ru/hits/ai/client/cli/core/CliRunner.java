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
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.service.scheduler.ReminderRecipientService;
import ru.hits.ai.application.service.session.SessionService;
import ru.hits.ai.client.cli.settings.CliMessages;
import ru.hits.ai.client.cli.settings.CliSettings;
import ru.hits.ai.client.telegram.settings.TelegramMessages;

import java.util.Locale;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "ai-helper.cli", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class CliRunner implements ApplicationRunner {

    private final CliSettings settings;
    private final CliAdapter adapter;
    private final SessionService sessionService;
    private final ReminderRecipientService reminderRecipientService;
    private final ApplicationContext context;

    @Override
    public void run(ApplicationArguments args) {
        try (CliTerminal terminal = CliTerminal.open(settings)) {
            printBanner(terminal);
            boolean running = true;
            while (running) {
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
                    adapter.handle(terminal, text);
                } catch (RuntimeException failure) {
                    log.warn("Ошибка обработки ввода CLI: {}", failure.getClass().getSimpleName());
                    terminal.println(TelegramMessages.AGENT_UNAVAILABLE);
                }
            }
        }
        System.exit(SpringApplication.exit(context));
    }

    private void printBanner(CliTerminal terminal) {
        terminal.println(CliMessages.BANNER);
        sessionService.activateLatestSession(SessionPlatform.CLI, CliSettings.USER_ID);
        terminal.println(adapter.describeSession());
        terminal.println(reminderRecipientService.findOwnerTelegramUserId().isPresent()
                ? CliMessages.REMINDERS_TO_TELEGRAM : CliMessages.REMINDERS_UNAVAILABLE);
        terminal.println(CliMessages.HINT);
    }
}
