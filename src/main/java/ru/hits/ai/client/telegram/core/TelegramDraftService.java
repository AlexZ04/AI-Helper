package ru.hits.ai.client.telegram.core;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.stereotype.Service;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

/**
 * Показывает промежуточные статусы в черновике сообщения Telegram.
 */
@Slf4j
@Service
public class TelegramDraftService {
    private final TelegramClient client;
    private final ScheduledExecutorService scheduler;

    @Autowired
    public TelegramDraftService(TelegramClient client) {
        this(client, Executors.newScheduledThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "telegram-draft");
            thread.setDaemon(true);
            return thread;
        }));
    }

    TelegramDraftService(TelegramClient client, ScheduledExecutorService scheduler) {
        this.client = client;
        this.scheduler = scheduler;
    }

    public Draft start(long chatId, String status) {
        Draft draft = new Draft(chatId, status);
        draft.refreshTask = scheduler.scheduleWithFixedDelay(draft::refresh, 0, 4, TimeUnit.SECONDS);
        return draft;
    }

    @PreDestroy
    public void shutdown() {
        scheduler.shutdownNow();
    }

    public final class Draft implements AutoCloseable {
        private final long chatId;
        private final int id = ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
        private volatile String status;
        private ScheduledFuture<?> refreshTask;
        private boolean closed;
        private boolean available = true;

        private Draft(long chatId, String status) {
            this.chatId = chatId;
            this.status = status;
        }

        public void update(String status) {
            this.status = status;
        }

        private synchronized void refresh() {
            if (closed || !available) return;
            try {
                available = client.sendProgressDraft(chatId, id, status);
            } catch (RuntimeException failure) {
                available = false;
                log.warn("Не удалось показать черновик Telegram: причина={}",
                        NestedExceptionUtils.getMostSpecificCause(failure).getClass().getSimpleName());
            }
        }

        @Override
        public synchronized void close() {
            closed = true;
            if (refreshTask != null) refreshTask.cancel(false);
        }
    }
}
