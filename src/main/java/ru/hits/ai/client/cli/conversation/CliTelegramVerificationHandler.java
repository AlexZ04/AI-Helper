package ru.hits.ai.client.cli.conversation;

import lombok.RequiredArgsConstructor;
import org.jline.reader.EndOfFileException;
import org.jline.reader.UserInterruptException;
import org.springframework.stereotype.Component;
import ru.hits.ai.application.service.identity.CliTelegramVerificationService;
import ru.hits.ai.client.cli.terminal.CliTerminal;

import java.util.Optional;

/**
 * Ведёт пользователя CLI через подтверждение Telegram-профиля.
 */
@Component
@RequiredArgsConstructor
public class CliTelegramVerificationHandler {

    private final CliTelegramVerificationService verification;

    public Optional<String> verify(CliTerminal terminal) {
        var verified = verification.findVerifiedTelegramUserId();
        if (verified.isPresent()) {
            terminal.println("Профиль Telegram уже подтверждён.");
            return verified;
        }

        String telegramId;
        try {
            telegramId = verification.requestCode();
        } catch (IllegalStateException failure) {
            terminal.println(failure.getMessage());
            return Optional.empty();
        }
        terminal.println("Код подтверждения отправлен в личный чат Telegram (ID " + telegramId + ").");
        while (verification.hasPendingCode()) {
            String code;
            try {
                code = terminal.readSecret("Код из Telegram (Enter для отмены): ");
            } catch (UserInterruptException | EndOfFileException failure) {
                return Optional.empty();
            }
            if (code.isBlank()) {
                return Optional.empty();
            }
            if (verification.verify(code)) {
                terminal.println("Профиль Telegram подтверждён.");
                return Optional.of(telegramId);
            }
            terminal.println(verification.hasPendingCode() ? "Неверный код." : "Код истёк или закончились попытки.");
        }
        return Optional.empty();
    }
}
