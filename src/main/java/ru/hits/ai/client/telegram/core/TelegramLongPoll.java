package ru.hits.ai.client.telegram.core;

import com.pengrad.telegrambot.UpdatesListener;
import com.pengrad.telegrambot.model.Update;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import ru.hits.ai.client.telegram.settings.TelegramBaseSettings;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

/**
 * Подключает обработчик обновлений Telegram через long polling.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TelegramLongPoll {

    private final TelegramClient client;
    private final TelegramAdapter adapter;
    private final TelegramBaseSettings settings;

    @EventListener(ApplicationReadyEvent.class)
    public void startListening() {
        client.startPolling(this::handleUpdates);
    }

    private int handleUpdates(List<Update> updates) {
        int lastConfirmedUpdate = UpdatesListener.CONFIRMED_UPDATES_NONE;
        for (Update update : updates) {
            try {
                if (update.callbackQuery() == null) {
                    adapter.handleIncomingMessage(update.message());
                } else {
                    adapter.handleCallbackQuery(update.callbackQuery());
                }
                lastConfirmedUpdate = update.updateId();
            } catch (RuntimeException failure) {
                log.warn("Ошибка обработки обновления Telegram {}: {}", update.updateId(), failure.getClass().getSimpleName());
                LockSupport.parkNanos(TimeUnit.SECONDS.toNanos(settings.getRetryDelaySeconds()));
                return lastConfirmedUpdate;
            }
        }

        return UpdatesListener.CONFIRMED_UPDATES_ALL;
    }

}
