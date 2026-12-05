package ru.hits.ai.client.telegram.core;

import com.pengrad.telegrambot.model.Message;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.agent.AgentResponse;
import ru.hits.ai.application.service.agent.AgentConversationService;
import ru.hits.ai.application.messages.AgentMessages;
import ru.hits.ai.client.telegram.image.TelegramImageSender;
import ru.hits.ai.client.telegram.voice.TelegramVoiceSender;

/**
 * Передаёт сообщения Telegram агенту и организует доставку ответа и вложений.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TelegramMessageService {
    private final TelegramClient client;
    private final TelegramInputService inputService;
    private final TelegramDraftService draftService;
    private final AgentConversationService conversationService;
    private final TelegramImageSender imageSender;
    private final TelegramVoiceSender voiceSender;

    public void respond(long chatId, long userId, Message message) {
        AgentResponse response;
        try (var draft = draftService.start(chatId, "Обрабатываю запрос")) {
            var input = inputService.read(message, draft::update);
            response = conversationService.respond(SessionPlatform.TELEGRAM, Long.toString(userId), input, draft::update);
        } catch (TelegramInputException failure) {
            client.sendMessage(chatId, failure.getMessage());
            return;
        } catch (RuntimeException failure) {
            log.warn("Ошибка обработки запроса Telegram: {}", failure.getClass().getSimpleName());
            client.sendMessage(chatId, AgentMessages.AGENT_UNAVAILABLE);
            return;
        }
        response.getNotifications().forEach(notice -> client.sendMessage(chatId, notice));
        response.getText().ifPresentOrElse(
                reply -> client.sendMarkdownMessage(chatId, reply),
                () -> client.sendMessage(chatId, AgentMessages.AGENT_UNAVAILABLE));
        imageSender.send(chatId, response.getImages());
        voiceSender.send(chatId, response.getSpeech());
    }
}
