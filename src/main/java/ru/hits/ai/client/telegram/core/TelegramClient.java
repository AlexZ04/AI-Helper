package ru.hits.ai.client.telegram.core;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.UpdatesListener;
import com.pengrad.telegrambot.model.request.Keyboard;
import com.pengrad.telegrambot.model.request.richmessages.InputRichMessage;
import com.pengrad.telegrambot.request.AnswerCallbackQuery;
import com.pengrad.telegrambot.request.GetUpdates;
import com.pengrad.telegrambot.request.SendMessage;
import com.pengrad.telegrambot.request.richmessages.SendRichMessage;
import com.pengrad.telegrambot.response.SendResponse;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import ru.hits.ai.client.telegram.settings.TelegramBaseSettings;

import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
class TelegramClient {

    private static final int MAX_MESSAGE_LENGTH = 4096;

    private final TelegramBaseSettings settings;

    @Value("${ai-helper.telegram.bot-token}")
    private String token;

    private TelegramBot bot;

    @PostConstruct
    void initialize() {
        if (token.isBlank() || !token.matches("[0-9]+:[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("Укажите корректный TELEGRAM_BOT_TOKEN");
        }

        bot = new TelegramBot.Builder(token)
                .apiUrl(settings.getApiBaseUrl().replaceFirst("/+$", "") + "/bot")
                .updateListenerSleep(TimeUnit.SECONDS.toMillis(settings.getRetryDelaySeconds()))
                .build();
    }

    public boolean isConfigured() {
        return bot != null;
    }

    public void startPolling(UpdatesListener listener) {
        if (!isConfigured()) {
            return;
        }

        GetUpdates request = new GetUpdates()
                .timeout(settings.getPollTimeoutSeconds())
                .allowedUpdates("message", "callback_query");

        bot.setUpdatesListener(listener, failure -> log.warn("Ошибка запроса обновлений Telegram"), request);
    }

    public void answerCallbackQuery(String callbackId) {
        bot.execute(new AnswerCallbackQuery(callbackId));
    }

    public void sendMessage(long chatId, String text) {
        sendMessage(chatId, text, null);
    }

    public void sendMarkdownMessage(long chatId, String markdown) {
        if (!isConfigured() || markdown.isBlank()) {
            return;
        }

        int start = 0;
        while (start < markdown.length()) {
            int end = markdownPartEnd(markdown, start);
            String part = markdown.substring(start, end);
            if (!part.isBlank()) {
                sendMarkdownPart(chatId, part);
            }
            start = end;
        }
    }

    private void sendMarkdownPart(long chatId, String markdown) {
        InputRichMessage message = new InputRichMessage().markdown(markdown);
        SendResponse response = bot.execute(new SendRichMessage(chatId, message));
        if (!response.isOk() && (response.errorCode() == 400 || response.errorCode() == 404)) {
            sendMessage(chatId, markdown);
            return;
        }
        checkSendResponse(response);
    }

    public void sendMessage(long chatId, String text, Keyboard keyboard) {
        if (!isConfigured()) {
            return;
        }

        int start = 0;
        while (start < text.length()) {
            int end = messagePartEnd(text, start);

            SendMessage request = new SendMessage(chatId, text.substring(start, end));
            if (end == text.length() && keyboard != null) {
                request.replyMarkup(keyboard);
            }
            checkSendResponse(bot.execute(request));
            start = end;
        }
    }

    private int markdownPartEnd(String markdown, int start) {
        int end = messagePartEnd(markdown, start);
        if (end < markdown.length()) {
            int lineEnd = markdown.lastIndexOf('\n', end - 1);
            if (lineEnd >= start + MAX_MESSAGE_LENGTH / 2) {
                return lineEnd + 1;
            }
        }
        return end;
    }

    private int messagePartEnd(String text, int start) {
        int end = Math.min(start + MAX_MESSAGE_LENGTH, text.length());
        if (end < text.length() && Character.isHighSurrogate(text.charAt(end - 1))) {
            return end - 1;
        }
        return end;
    }

    public int sendReminder(long chatId, String text) {
        SendResponse response = bot.execute(new SendMessage(chatId, text));
        return response.isOk() ? 0 : (response.errorCode() > 0 ? response.errorCode() : 503);
    }

    private void checkSendResponse(SendResponse response) {
        if (response.isOk()) {
            return;
        }

        int errorCode = response.errorCode();
        if (errorCode == 400 || errorCode == 403) {
            log.warn("Telegram отклонил ответ. Код: {}", errorCode);
            return;
        }

        throw new IllegalStateException("Ошибка отправки сообщения Telegram. Код: " + errorCode);
    }

    @PreDestroy
    public void close() {
        if (!isConfigured()) {
            return;
        }

        bot.removeGetUpdatesListener();
        bot.shutdown();
    }
}
