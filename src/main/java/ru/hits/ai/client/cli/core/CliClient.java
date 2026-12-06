package ru.hits.ai.client.cli.core;

import org.jline.reader.EndOfFileException;
import org.jline.reader.UserInterruptException;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;
import ru.hits.ai.client.cli.protocol.CliEventType;
import ru.hits.ai.client.cli.settings.CliMessages;
import ru.hits.ai.client.cli.settings.CliSettings;
import ru.hits.ai.client.cli.terminal.CliTerminal;
import ru.hits.ai.client.cli.terminal.CliTerminalFactory;

import java.io.EOFException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

/**
 * Открывает интерактивный терминал и подключает его к основному приложению.
 */
public final class CliClient {

    private static final String PORT_PROPERTY = "ai-helper.cli.port";

    private CliClient() {
    }

    public static int run(String[] args) {
        try {
            Properties local = loadLocalSettings();
            String key = System.getenv().getOrDefault("AGENT_ACCESS_KEY", local.getProperty("AGENT_ACCESS_KEY", ""));
            if (key.isBlank()) {
                System.err.println("Укажите AGENT_ACCESS_KEY в .env для подключения CLI.");
                return 1;
            }

            var overrides = new CliSettings();
            int port = readOptions(args, overrides);
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(CliServer.HOST, port), CliServer.HANDSHAKE_TIMEOUT_MILLIS);
                socket.setSoTimeout(CliServer.HANDSHAKE_TIMEOUT_MILLIS);
                var connection = new CliConnectionService(socket);
                connection.sendMessage(CliEventType.AUTH, key);
                var response = connection.receiveMessage();
                if (response.getEventType() == CliEventType.ERROR) {
                    System.err.println(response.getText());
                    return 1;
                }
                var history = connection.receiveMessage();
                if (response.getEventType() != CliEventType.READY || history.getEventType() != CliEventType.HISTORY) {
                    throw new IOException("Сервер вернул неизвестный ответ.");
                }
                if (overrides.getAnsi() == null) {
                    overrides.setAnsi(response.getText());
                }
                if (overrides.getHistoryFile() == null) {
                    overrides.setHistoryFile(history.getText());
                }

                socket.setSoTimeout(0);
                try (CliTerminal terminal = new CliTerminalFactory(overrides).open()) {
                    interact(connection, terminal);
                }
            }
            return 0;
        } catch (ConnectException failure) {
            System.err.println("CLI не подключился. Сначала запустите основное приложение AI-Helper и проверьте ai-helper.cli.port в application.yaml.");
        } catch (EndOfFileException | UserInterruptException failure) {
            return 0;
        } catch (IOException | UncheckedIOException | IllegalArgumentException failure) {
            System.err.println("CLI: " + failure.getMessage());
        }
        return 1;
    }

    private static Properties loadLocalSettings() throws IOException {
        var local = new Properties();
        Path file = Path.of(".env");
        if (Files.exists(file)) {
            try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                local.load(reader);
            }
        }
        return local;
    }

    private static int readOptions(String[] args, CliSettings overrides) throws IOException {
        var configuration = new ClassPathResource("application.yaml");
        String portSetting = new YamlPropertySourceLoader().load(configuration.getFilename(), configuration).stream()
                .filter(source -> source.containsProperty(PORT_PROPERTY))
                .map(source -> String.valueOf(source.getProperty(PORT_PROPERTY)))
                .findFirst()
                .orElse(Integer.toString(overrides.getPort()));
        for (String arg : args) {
            String[] option = arg.split("=", 2);
            if (option.length != 2 || option[1].isBlank()) {
                throw new IllegalArgumentException("Параметр CLI должен быть задан в формате --имя=значение.");
            }
            switch (option[0]) {
                case "--" + PORT_PROPERTY -> portSetting = option[1];
                case "--ai-helper.cli.ansi" -> overrides.setAnsi(option[1]);
                case "--ai-helper.cli.history-file" -> overrides.setHistoryFile(option[1]);
                default -> throw new IllegalArgumentException("Неизвестный параметр CLI: " + option[0]);
            }
        }
        int port = Integer.parseInt(portSetting);
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Порт CLI должен быть от 1 до 65535.");
        }
        return port;
    }

    private static void interact(CliConnectionService connection, CliTerminal terminal) throws IOException {
        try {
            while (true) {
                var message = connection.receiveMessage();
                switch (message.getEventType()) {
                    case READ_LINE -> {
                        String line = terminal.readLine();
                        if (CliMessages.EXIT_COMMANDS.contains(line.strip().toLowerCase(Locale.ROOT))) {
                            return;
                        }
                        connection.sendMessage(CliEventType.INPUT, line);
                    }
                    case READ_SECRET -> connection.sendMessage(CliEventType.INPUT, readSecret(terminal, message.getText()));
                    case TEXT -> terminal.println(message.getText());
                    case NOTICE -> terminal.printNotice(message.getText());
                    case MARKDOWN -> terminal.printMarkdown(message.getText());
                    case PROGRESS -> terminal.showProgress(message.getText());
                    case STOP_PROGRESS -> terminal.stopProgress();
                    default -> throw new IOException("Сервер вернул неизвестное событие CLI.");
                }
            }
        } catch (UncheckedIOException failure) {
            if (failure.getCause() instanceof EOFException) {
                throw new IOException("Основное приложение закрыло подключение.", failure);
            }
            throw failure;
        }
    }

    private static String readSecret(CliTerminal terminal, String prompt) {
        try {
            return terminal.readSecret(prompt);
        } catch (UserInterruptException | EndOfFileException failure) {
            return "";
        }
    }
}
