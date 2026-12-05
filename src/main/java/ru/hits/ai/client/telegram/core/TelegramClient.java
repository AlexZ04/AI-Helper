package ru.hits.ai.client.telegram.core;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.UpdatesListener;
import com.pengrad.telegrambot.model.request.Keyboard;
import com.pengrad.telegrambot.model.request.richmessages.InputRichMessage;
import com.pengrad.telegrambot.request.AnswerCallbackQuery;
import com.pengrad.telegrambot.request.GetUpdates;
import com.pengrad.telegrambot.request.GetFile;
import com.pengrad.telegrambot.request.SendMessage;
import com.pengrad.telegrambot.request.SendPhoto;
import com.pengrad.telegrambot.request.SendVoice;
import com.pengrad.telegrambot.request.SendVideo;
import com.pengrad.telegrambot.request.SendMessageDraft;
import com.pengrad.telegrambot.request.richmessages.SendRichMessage;
import com.pengrad.telegrambot.request.richmessages.SendRichMessageDraft;
import com.pengrad.telegrambot.response.SendResponse;
import com.pengrad.telegrambot.response.GetFileResponse;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import ru.hits.ai.client.telegram.settings.TelegramBaseSettings;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

/**
 * Оборачивает обращения к Telegram Bot API для остальных частей приложения.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TelegramClient {

    private static final int MAX_MESSAGE_LENGTH = 4096;

    private final TelegramBaseSettings settings;

    @Value("${ai-helper.telegram.enabled:true}")
    private boolean enabled;

    @Value("${ai-helper.telegram.bot-token}")
    private String token;

    private TelegramBot bot;
    private TelegramBot progressBot;
    private final Map<Long, Integer> activeDraftIds = new ConcurrentHashMap<>();

    public GetFileResponse getFile(String fileId) {
        return bot.execute(new GetFile(fileId));
    }

    @PostConstruct
    void initialize() {
        if (!enabled) {
            return;
        }
        if (token.isBlank() || !token.matches("[0-9]+:[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("Укажите корректный TELEGRAM_BOT_TOKEN");
        }

        bot = new TelegramBot.Builder(token)
                .apiUrl(settings.getApiBaseUrl().replaceFirst("/+$", "") + "/bot")
                .updateListenerSleep(TimeUnit.SECONDS.toMillis(settings.getRetryDelaySeconds()))
                .build();
        progressBot = new TelegramBot.Builder(token)
                .apiUrl(settings.getApiBaseUrl().replaceFirst("/+$", "") + "/bot")
                .okHttpClient(new okhttp3.OkHttpClient.Builder()
                        .callTimeout(3, TimeUnit.SECONDS).build())
                .build();
    }

    public boolean sendProgressDraft(long chatId, int draftId, String text) {
        if (progressBot == null) return false;
        activeDraftIds.put(chatId, draftId);
        var response = progressBot.execute(new SendMessageDraft(chatId, draftId, text));
        if (!response.isOk()) {
            log.warn("Telegram отклонил черновик. Код: {}", response.errorCode());
        }
        return response.isOk();
    }

    private void finalizeProgressDraft(long chatId, InputRichMessage content) {
        Integer draftId = activeDraftIds.get(chatId);
        if (draftId == null || progressBot == null) return;
        try {
            var response = progressBot.execute(new SendRichMessageDraft(chatId, draftId, content));
            if (!response.isOk()) {
                log.warn("Telegram отклонил завершение черновика. Код: {}", response.errorCode());
            }
        } catch (RuntimeException failure) {
            log.warn("Не удалось завершить черновик Telegram");
        }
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

    public boolean sendPhoto(long chatId, byte[] image) {
        SendResponse response = bot.execute(new SendPhoto(chatId, image));
        if (!response.isOk()) {
            log.warn("Telegram отклонил изображение. Код: {}", response.errorCode());
        }
        return response.isOk();
    }

    public boolean sendVoice(long chatId, byte[] audio) {
        SendResponse response = bot.execute(new SendVoice(chatId, audio).fileName("speech.mp3").contentType("audio/mpeg"));
        if (!response.isOk()) {
            log.warn("Telegram отклонил голосовое сообщение. Код: {}", response.errorCode());
        }
        return response.isOk();
    }

    public boolean sendVideo(long chatId, String url, String caption) {
        SendResponse response = bot.execute(new SendVideo(chatId, url).caption(caption).supportsStreaming(true));
        if (!response.isOk()) {
            log.warn("Telegram отклонил видео. Код: {}", response.errorCode());
        }
        return response.isOk();
    }

    public boolean sendVideo(long chatId, byte[] video, String caption) {
        SendResponse response = bot.execute(new SendVideo(chatId, video).fileName("generated.mp4")
                .contentType("video/mp4").caption(caption).supportsStreaming(true));
        if (!response.isOk()) {
            log.warn("Telegram отклонил видео. Код: {}", response.errorCode());
        }
        return response.isOk();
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
        try {
            finalizeProgressDraft(chatId, message);
            SendResponse response = bot.execute(new SendRichMessage(chatId, message));
            if (!response.isOk() && (response.errorCode() == 400 || response.errorCode() == 404)) {
                sendMessage(chatId, markdown);
                return;
            }
            checkSendResponse(response);
        } finally {
            activeDraftIds.remove(chatId);
        }
    }

    public void sendMessage(long chatId, String text, Keyboard keyboard) {
        if (!isConfigured()) {
            return;
        }

        int start = 0;
        while (start < text.length()) {
            int end = messagePartEnd(text, start);

            String part = text.substring(start, end);
            SendMessage request = new SendMessage(chatId, part);
            if (end == text.length() && keyboard != null) {
                request.replyMarkup(keyboard);
            }
            try {
                finalizeProgressDraft(chatId, new InputRichMessage().html(part
                        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")));
                checkSendResponse(bot.execute(request));
            } finally {
                activeDraftIds.remove(chatId);
            }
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

    public boolean sendVerificationCode(long chatId, String code) {
        if (token == null || !token.matches("[0-9]+:[A-Za-z0-9_-]+")) {
            return false;
        }
        var sender = new TelegramBot.Builder(token)
                .apiUrl(settings.getApiBaseUrl().replaceFirst("/+$", "") + "/bot")
                .okHttpClient(new okhttp3.OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build())
                .build();
        try {
            return sender.execute(new SendMessage(chatId, "Код подтверждения Telegram для CLI: " + code + ". Действует 5 минут.")).isOk();
        } catch (RuntimeException failure) {
            log.warn("Ошибка отправки кода подтверждения Telegram: {}", failure.getClass().getSimpleName());
            return false;
        } finally {
            sender.shutdown();
        }
    }

    public int sendReminder(long chatId, String text) {
        if (!isConfigured()) {
            return 503;
        }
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
        if (progressBot != null) progressBot.shutdown();
    }
}
