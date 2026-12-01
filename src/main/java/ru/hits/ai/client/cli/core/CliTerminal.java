package ru.hits.ai.client.cli.core;

import lombok.extern.slf4j.Slf4j;
import org.jline.reader.Candidate;
import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.ParsedLine;
import org.jline.reader.UserInterruptException;
import org.jline.reader.impl.DefaultParser;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.client.cli.settings.CliMessages;
import ru.hits.ai.client.cli.settings.CliSettings;

import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

@Slf4j
public final class CliTerminal implements AutoCloseable {

    private static final String SPINNER = "|/-\\";
    private static final long FRAME_MILLIS = 120;
    private static final String ANSI_DIM = "\u001b[90m";
    private static final String ANSI_RESET = "\u001b[0m";
    private static final String ERASE_LINE = "\u001b[K";

    private final Terminal terminal;
    private final LineReader reader;
    private final PrintWriter out;
    private final boolean ansi;
    private final ScheduledExecutorService ticker;
    private ScheduledFuture<?> frame;
    private String status;
    private int frameIndex;
    private int printedLength;

    private CliTerminal(Terminal terminal, LineReader reader, boolean ansi) {
        this.terminal = terminal;
        this.reader = reader;
        this.out = new PrintWriter(new OutputStreamWriter(terminal.output(), System.out.charset()), true);
        this.ansi = ansi;
        this.ticker = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "cli-progress");
            thread.setDaemon(true);
            return thread;
        });
    }

    public static CliTerminal open(CliSettings settings) {
        Terminal terminal = createTerminal();
        try {
            DefaultParser parser = new DefaultParser();
            parser.setEscapeChars(new char[0]);
            LineReader reader = LineReaderBuilder.builder()
                    .terminal(terminal)
                    .parser(parser)
                    .completer(CliTerminal::completeCommand)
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
        for (AgentCommands command : AgentCommands.values()) {
            commands.put(command.getValue(), command.getDescription());
        }
        commands.forEach((value, description) -> {
            if (value.startsWith(word)) {
                candidates.add(new Candidate(value, description, null, null, null, null, true));
            }
        });
    }

    public String readLine() throws UserInterruptException, EndOfFileException {
        return reader.readLine(CliMessages.PROMPT);
    }

    public void println(String text) {
        print(text + "\n");
    }

    public void printNotice(String text) {
        println(ansi ? ANSI_DIM + text + ANSI_RESET : text);
    }

    public void printMarkdown(String markdown) {
        String rendered = CliMarkdownRenderer.render(markdown, ansi);
        if (!rendered.isBlank()) {
            print(rendered);
        }
    }

    public void showProgress(String status) {
        synchronized (out) {
            this.status = status;
            if (frame == null) {
                frame = ticker.scheduleWithFixedDelay(this::drawFrame, FRAME_MILLIS, FRAME_MILLIS, TimeUnit.MILLISECONDS);
            }
            drawFrame();
        }
    }

    public void stopProgress() {
        synchronized (out) {
            if (frame != null) {
                frame.cancel(false);
                frame = null;
            }
            if (status != null) {
                print(ansi ? "\r" + ERASE_LINE : "\r" + " ".repeat(printedLength) + "\r");
                status = null;
                printedLength = 0;
            }
        }
    }

    private void drawFrame() {
        synchronized (out) {
            String line = "[" + SPINNER.charAt(frameIndex++ % SPINNER.length()) + "] " + status;
            String padding = ansi ? ERASE_LINE : " ".repeat(Math.max(0, printedLength - line.length()));
            print((ansi ? ANSI_DIM : "") + "\r" + line + padding + (ansi ? ANSI_RESET : ""));
            printedLength = line.length();
        }
    }

    private void print(String text) {
        synchronized (out) {
            out.print(text);
            out.flush();
        }
    }

    @Override
    public void close() {
        ticker.shutdownNow();
        try {
            reader.getHistory().save();
            terminal.close();
        } catch (IOException failure) {
            log.warn("Не удалось завершить работу терминала CLI: {}", failure.getClass().getSimpleName());
        }
    }
}
