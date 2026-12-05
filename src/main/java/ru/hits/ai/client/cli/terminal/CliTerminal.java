package ru.hits.ai.client.cli.terminal;

import lombok.extern.slf4j.Slf4j;
import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.UserInterruptException;
import org.jline.terminal.Terminal;
import ru.hits.ai.client.cli.settings.CliMessages;

import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Управляет вводом, выводом и отображением статусов в CLI.
 */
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

    CliTerminal(Terminal terminal, LineReader reader, boolean ansi) {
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

    public String readLine() throws UserInterruptException, EndOfFileException {
        return reader.readLine(CliMessages.PROMPT);
    }

    public String readSecret(String prompt) {
        Object previous = reader.getVariable(LineReader.DISABLE_HISTORY);
        reader.setVariable(LineReader.DISABLE_HISTORY, true);
        try {
            return reader.readLine(prompt, '*');
        } finally {
            reader.setVariable(LineReader.DISABLE_HISTORY, previous);
        }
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
            if (status == null) {
                return;
            }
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
        try (terminal) {
            reader.getHistory().save();
        } catch (IOException failure) {
            log.warn("Не удалось завершить работу терминала CLI: {}", failure.getClass().getSimpleName());
        }
    }
}
