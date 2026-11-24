package ru.hits.ai.client.telegram.core;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.UpdatesListener;
import com.pengrad.telegrambot.request.GetUpdates;
import com.pengrad.telegrambot.request.SendMessage;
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
                .allowedUpdates("message");

        bot.setUpdatesListener(listener, failure -> log.warn("Ошибка запроса обновлений Telegram"), request);
    }

    public void sendMessage(long chatId, String text) {
        if (!isConfigured()) {
            return;
        }

        int start = 0;
        while (start < text.length()) {
            int end = Math.min(start + MAX_MESSAGE_LENGTH, text.length());
            if (end < text.length() && Character.isHighSurrogate(text.charAt(end - 1))) {
                end--;
            }

            sendMessagePart(chatId, text.substring(start, end));
            start = end;
        }
    }

    private void sendMessagePart(long chatId, String text) {
        SendResponse response = bot.execute(new SendMessage(chatId, text));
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
