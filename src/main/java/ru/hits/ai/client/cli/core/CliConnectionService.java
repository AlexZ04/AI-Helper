package ru.hits.ai.client.cli.core;

import ru.hits.ai.client.cli.protocol.CliEventType;
import ru.hits.ai.client.cli.protocol.CliMessage;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Передаёт команды и события терминала через локальное соединение с ограничением размера сообщений.
 */
public final class CliConnectionService {

    private static final int MAX_MESSAGE_BYTES = 2 * 1024 * 1024;

    private final DataInputStream input;
    private final DataOutputStream output;

    public CliConnectionService(Socket socket) throws IOException {
        input = new DataInputStream(socket.getInputStream());
        output = new DataOutputStream(socket.getOutputStream());
    }

    public void sendMessage(CliEventType eventType, String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        try {
            if (bytes.length > MAX_MESSAGE_BYTES) {
                throw new IOException("Сообщение CLI слишком большое.");
            }
            output.writeByte(eventType.ordinal());
            output.writeInt(bytes.length);
            output.write(bytes);
            output.flush();
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    public CliMessage receiveMessage() {
        try {
            int eventCode = input.readUnsignedByte();
            int size = input.readInt();
            CliEventType[] eventTypes = CliEventType.values();
            if (eventCode >= eventTypes.length || size < 0 || size > MAX_MESSAGE_BYTES) {
                throw new IOException("Некорректное сообщение CLI.");
            }
            byte[] bytes = new byte[size];
            input.readFully(bytes);
            return new CliMessage(eventTypes[eventCode], new String(bytes, StandardCharsets.UTF_8));
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    public String requestCommandLine() {
        return requestTerminalInput(CliEventType.READ_LINE, "");
    }

    public String readSecret(String prompt) {
        return requestTerminalInput(CliEventType.READ_SECRET, prompt);
    }

    private String requestTerminalInput(CliEventType eventType, String prompt) {
        sendMessage(eventType, prompt);
        CliMessage response = receiveMessage();
        if (response.getEventType() != CliEventType.INPUT) {
            throw new UncheckedIOException(new EOFException("Терминал отключён."));
        }
        return response.getText();
    }

    public void println(String text) {
        sendMessage(CliEventType.TEXT, text);
    }

    public void printNotice(String text) {
        sendMessage(CliEventType.NOTICE, text);
    }

    public void printMarkdown(String markdown) {
        sendMessage(CliEventType.MARKDOWN, markdown);
    }

    public void showProgress(String status) {
        sendMessage(CliEventType.PROGRESS, status);
    }

    public void stopProgress() {
        sendMessage(CliEventType.STOP_PROGRESS, "");
    }
}
