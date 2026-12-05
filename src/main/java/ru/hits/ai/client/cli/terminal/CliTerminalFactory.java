package ru.hits.ai.client.cli.terminal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jline.reader.Candidate;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.ParsedLine;
import org.jline.reader.impl.DefaultParser;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.springframework.stereotype.Component;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.client.cli.settings.CliMessages;
import ru.hits.ai.client.cli.settings.CliSettings;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Настраивает терминал JLine, историю команд и автодополнение.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CliTerminalFactory {

    private final CliSettings settings;

    public CliTerminal open() {
        Terminal terminal = createTerminal();
        try {
            DefaultParser parser = new DefaultParser();
            parser.setEscapeChars(new char[0]);
            LineReader reader = LineReaderBuilder.builder()
                    .terminal(terminal)
                    .parser(parser)
                    .completer(CliTerminalFactory::completeCommand)
                    .build();
            configureHistory(reader, Path.of(settings.getHistoryFile()));
            reader.unsetOpt(LineReader.Option.HISTORY_BEEP);
            return new CliTerminal(terminal, reader, resolveAnsi(terminal, settings.getAnsi()));
        } catch (RuntimeException failure) {
            closeQuietly(terminal);
            throw failure;
        }
    }

    private static void closeQuietly(Terminal terminal) {
        try {
            terminal.close();
        } catch (IOException ignored) {

        }
    }

    private static Terminal createTerminal() {
        try {
            TerminalBuilder builder = TerminalBuilder.builder().system(true);
            if (System.console() == null) {
                builder.stdinEncoding(StandardCharsets.UTF_8);
            }
            return builder.build();
        } catch (IOException failure) {
            log.warn("Системный терминал недоступен, ввод работает без редактирования: {}",
                    failure.getClass().getSimpleName());
            try {
                return TerminalBuilder.builder().dumb(true).build();
            } catch (IOException unusable) {
                throw new UncheckedIOException("Не удалось запустить терминал CLI", unusable);
            }
        }
    }

    private static void configureHistory(LineReader reader, Path historyFile) {
        try {
            Files.createDirectories(historyFile.toAbsolutePath().getParent());
            reader.setVariable(LineReader.HISTORY_FILE, historyFile);
        } catch (IOException | RuntimeException failure) {
            log.warn("История команд CLI не сохраняется: {}", failure.getClass().getSimpleName());
        }
    }

    private static boolean resolveAnsi(Terminal terminal, String setting) {
        String mode = Objects.requireNonNullElse(setting, "auto").strip().toLowerCase(Locale.ROOT);
        return switch (mode) {
            case "always" -> true;
            case "never" -> false;
            default -> !Terminal.TYPE_DUMB.equals(terminal.getType()) && System.getenv("NO_COLOR") == null;
        };
    }

    private static void completeCommand(LineReader reader, ParsedLine line, List<Candidate> candidates) {
        String word = line.word();
        if (line.wordIndex() != 0 || !word.startsWith("/")) {
            return;
        }
        Map<String, String> commands = new LinkedHashMap<>();
        commands.put(CliMessages.EXIT_COMMAND, CliMessages.EXIT_DESCRIPTION);
        commands.put(CliMessages.VERIFY_TELEGRAM_COMMAND, CliMessages.VERIFY_TELEGRAM_DESCRIPTION);
        for (AgentCommands command : AgentCommands.values()) {
            commands.put(command.getValue(), command.getDescription());
        }
        commands.forEach((value, description) -> {
            if (value.startsWith(word)) {
                candidates.add(new Candidate(value, description, null, null, null, null, true));
            }
        });
    }
}
