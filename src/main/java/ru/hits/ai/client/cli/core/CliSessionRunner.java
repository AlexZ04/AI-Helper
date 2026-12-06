package ru.hits.ai.client.cli.core;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.hits.ai.application.messages.AgentMessages;
import ru.hits.ai.application.service.scheduler.ReminderRecipientService;
import ru.hits.ai.client.cli.conversation.CliSessionService;
import ru.hits.ai.client.cli.settings.CliMessages;

import java.io.UncheckedIOException;

/**
 * Обрабатывает команды подключённого терминала в контексте основного приложения.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CliSessionRunner {

    private final CliInputHandler inputHandler;
    private final CliSessionService sessions;
    private final ReminderRecipientService reminderRecipientService;

    void run(CliConnectionService terminal) {
        inputHandler.resetOptions();
        terminal.println(CliMessages.BANNER);
        sessions.activateLatestSession();
        terminal.println(sessions.describeActiveSession());
        terminal.println(reminderRecipientService.findOwnerTelegramUserId().isPresent()
                ? CliMessages.REMINDERS_TO_TELEGRAM : CliMessages.REMINDERS_UNAVAILABLE);
        terminal.println(CliMessages.HINT);

        while (true) {
            String input = terminal.requestCommandLine();
            if (!input.isBlank()) {
                try {
                    inputHandler.handle(terminal, input);
                } catch (UncheckedIOException disconnected) {
                    throw disconnected;
                } catch (RuntimeException failure) {
                    log.warn("Ошибка обработки ввода CLI: {}", failure.getClass().getSimpleName());
                    terminal.println(AgentMessages.AGENT_UNAVAILABLE);
                }
            }
        }
    }
}
