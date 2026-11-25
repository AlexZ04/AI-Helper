package ru.hits.ai.client.telegram.core;

import com.pengrad.telegrambot.model.CallbackQuery;
import com.pengrad.telegrambot.model.Chat;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.model.message.MaybeInaccessibleMessage;
import com.pengrad.telegrambot.model.request.InlineKeyboardButton;
import com.pengrad.telegrambot.model.request.InlineKeyboardMarkup;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ru.hits.ai.agent.Agent;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.models.command.AgentCommandSelection;
import ru.hits.ai.application.service.command.AgentCommandService;
import ru.hits.ai.application.service.session.SessionService;
import ru.hits.ai.client.telegram.service.TelegramAccessService;
import ru.hits.ai.client.telegram.settings.TelegramBaseSettings;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import static ru.hits.ai.client.telegram.settings.TelegramMessages.*;

@Service
@RequiredArgsConstructor
public class TelegramAdapter {

    private static final String START_COMMAND = "/start";

    private final TelegramClient client;
    private final Agent agent;
    private final AgentCommandService agentCommandService;
    private final SessionService sessionService;
    private final TelegramAccessService telegramAccessService;
    private final TelegramBaseSettings settings;

    @Value("${ai-helper.telegram.agent-key}")
    private String agentKey;

    @PostConstruct
    void validateAgentKey() {
        if (client.isConfigured() && agentKey.isBlank()) {
            throw new IllegalArgumentException("Укажите AGENT_ACCESS_KEY для авторизации в Telegram");
        }
    }

    public void handleIncomingMessage(Message message) {
        if (!client.isConfigured() || message == null || message.chat() == null || message.chat().type() != Chat.Type.Private
                || message.chat().id() == null || message.from() == null || message.from().id() == null
                || Boolean.TRUE.equals(message.from().isBot())) {
            return;
        }

        Long chatId = message.chat().id();
        Long userId = message.from().id();
        String text = Objects.requireNonNullElse(message.text(), "");
        String command = text.split("\\s+", 2)[0];

        if (START_COMMAND.equals(command)) {
            processStartCommand(chatId, userId);
            return;
        }

        if (isUserAuthorized(userId)) {
            if (text.startsWith("/")) {
                respondToCommand(chatId, userId, text);
            } else {
                responseToUser(chatId, userId, text);
            }
            return;
        }

        client.sendMessage(chatId, checkAccess(message.from().id(), text));
    }

    public void handleCallbackQuery(CallbackQuery callback) {
        if (!client.isConfigured() || callback.id() == null) {
            return;
        }
        client.answerCallbackQuery(callback.id());

        MaybeInaccessibleMessage message = callback.maybeInaccessibleMessage();
        String data = callback.data();
        if (message == null || message.chat() == null || message.chat().type() != Chat.Type.Private
                || message.chat().id() == null || callback.from() == null || callback.from().id() == null
                || Boolean.TRUE.equals(callback.from().isBot())
                || !message.chat().id().equals(callback.from().id())
                || data == null || !isCommandCallback(data)
                || !isUserAuthorized(callback.from().id())) {
            return;
        }

        respondToCommand(message.chat().id(), callback.from().id(), data);
    }

    private boolean isCommandCallback(String data) {
        String changeModel = AgentCommands.CHANGE_MODEL.getValue();
        return data.startsWith(AgentCommands.SWITCH_SESSION.getValue() + " ")
                || data.equals(changeModel)
                || data.startsWith(changeModel + " ");
    }

    private void respondToCommand(long chatId, long userId, String text) {
        AgentCommandResult result = agentCommandService.processCommand(text, SessionPlatform.TELEGRAM, Long.toString(userId));
        List<AgentCommandSelection> selections = result.getSelections();
        if (selections.isEmpty()) {
            client.sendMessage(chatId, result.getText());
            return;
        }

        InlineKeyboardMarkup keyboard = new InlineKeyboardMarkup();
        for (AgentCommandSelection selection : selections) {
            keyboard.addRow(new InlineKeyboardButton(selection.getLabel()).callbackData(selection.getCommand()));
        }
        if (result.getNextPageCommand() != null) {
            keyboard.addRow(new InlineKeyboardButton(MORE_SESSIONS).callbackData(result.getNextPageCommand()));
        }
        client.sendMessage(chatId, result.getText(), keyboard);
    }

    private void responseToUser(long chatId, long userId, String text) {
        if (text.isBlank()) {
            client.sendMessage(chatId, AGENT_TEXT_REQUIRED);
            return;
        }

        UUID sessionId = sessionService.getOrCreateActiveSession(SessionPlatform.TELEGRAM, Long.toString(userId));
        agent.respond(sessionId, text).ifPresentOrElse(
                reply -> client.sendMarkdownMessage(chatId, reply),
                () -> client.sendMessage(chatId, AGENT_UNAVAILABLE)
        );
    }

    private void processStartCommand(long chatId, long userId) {
        sessionService.startNewSession(SessionPlatform.TELEGRAM, Long.toString(userId));
        client.sendMessage(chatId, settings.getStartMessage());
    }

    private boolean isUserAuthorized(Long userId) {
        return telegramAccessService.isUserTrusted(userId);
    }

    private String checkAccess(Long userId, String text) {
        if (text.isBlank()) {
            return INVALID_KEY;
        }

        if (!telegramAccessService.isAttemptCounted(userId, settings.getMaxLoginAttempts(), settings.getLoginWindowSeconds())) {
            return TOO_MANY_ATTEMPTS;
        }

        if (!isAgentKey(text)) {
            return INVALID_KEY;
        }

        telegramAccessService.grantAccessByUserId(userId);
        return ACCESS_GRANTED;
    }

    private boolean isAgentKey(String text) {
        return MessageDigest.isEqual(agentKey.getBytes(StandardCharsets.UTF_8), text.getBytes(StandardCharsets.UTF_8));
    }
}
