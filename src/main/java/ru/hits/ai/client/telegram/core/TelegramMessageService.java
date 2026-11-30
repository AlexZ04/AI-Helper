package ru.hits.ai.client.telegram.core;

import com.pengrad.telegrambot.model.Message;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ru.hits.ai.agent.Agent;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.agent.AgentResponse;
import ru.hits.ai.application.service.session.SessionService;
import ru.hits.ai.client.telegram.settings.TelegramMessages;
import ru.hits.ai.client.telegram.image.TelegramImageSender;
import ru.hits.ai.client.telegram.voice.TelegramVoiceSender;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class TelegramMessageService {
    private final TelegramClient client;
    private final TelegramInputService inputService;
    private final TelegramDraftService draftService;
    private final SessionService sessionService;
    private final Agent agent;
    private final TelegramImageSender imageSender;
    private final TelegramVoiceSender voiceSender;

    public void respond(long chatId, long userId, Message message) {
        AgentResponse response;
        try (var draft = draftService.start(chatId, "Обрабатываю запрос")) {
            var input = inputService.read(message, draft::update);
            UUID sessionId = sessionService.getOrCreateActiveSession(SessionPlatform.TELEGRAM, Long.toString(userId));
            response = agent.respondWithNotifications(sessionId, input, SessionPlatform.TELEGRAM,
                    Long.toString(userId), draft::update);
        } catch (TelegramInputException failure) {
            client.sendMessage(chatId, failure.getMessage());
            return;
        } catch (RuntimeException failure) {
            log.warn("Ошибка обработки запроса Telegram: {}", failure.getClass().getSimpleName());
            client.sendMessage(chatId, TelegramMessages.AGENT_UNAVAILABLE);
            return;
        }
        response.getNotifications().forEach(notice -> client.sendMessage(chatId, notice));
        response.getText().ifPresentOrElse(
                reply -> client.sendMarkdownMessage(chatId, reply),
                () -> client.sendMessage(chatId, TelegramMessages.AGENT_UNAVAILABLE));
        imageSender.send(chatId, response.getImages());
        voiceSender.send(chatId, response.getSpeech());
    }
}
