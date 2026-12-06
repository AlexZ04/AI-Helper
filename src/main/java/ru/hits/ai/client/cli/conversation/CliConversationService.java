package ru.hits.ai.client.cli.conversation;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.agent.AgentResponse;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.service.agent.AgentConversationService;
import ru.hits.ai.application.service.calendar.CalendarSubscribeHandler;
import ru.hits.ai.client.cli.input.CliMessageParser;
import ru.hits.ai.client.cli.output.CliAttachmentWriter;
import ru.hits.ai.client.cli.core.CliConnectionService;
import ru.hits.ai.application.messages.AgentMessages;

/**
 * Передаёт сообщения CLI агенту и показывает ответы в терминале.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CliConversationService {

    private static final String REQUEST_STATUS = "Обрабатываю запрос";

    private final CliMessageParser messageParser;
    private final CliAttachmentWriter attachmentWriter;
    private final AgentConversationService conversationService;
    private final CliTelegramVerificationHandler verification;
    private final CalendarSubscribeHandler calendarSubscriptions;

    public void respond(CliConnectionService terminal, String text) {
        ChatMessageRequest input;
        try {
            input = messageParser.parse(text);
        } catch (IllegalArgumentException failure) {
            terminal.println(failure.getMessage());
            return;
        }

        AgentResponse response = null;
        try {
            terminal.showProgress(REQUEST_STATUS);
            response = conversationService.respond(SessionPlatform.CLI, CliSessionService.LOCAL_USER_ID, input,
                    terminal::showProgress);
        } catch (RuntimeException failure) {
            log.warn("Ошибка обработки запроса CLI: {}", failure.getClass().getSimpleName());
        } finally {
            terminal.stopProgress();
        }

        if (response == null) {
            terminal.println(AgentMessages.AGENT_UNAVAILABLE);
            return;
        }

        response.getNotifications().forEach(terminal::printNotice);
        response.getText().ifPresentOrElse(terminal::printMarkdown,
                () -> terminal.println(AgentMessages.AGENT_UNAVAILABLE));
        attachmentWriter.saveImages(response.getImages()).forEach(terminal::println);
        attachmentWriter.saveSpeech(response.getSpeech()).forEach(terminal::println);
        var pendingSubscription = response.getPendingCalendarSubscription();
        if (pendingSubscription != null) {
            verification.verify(terminal)
                    .ifPresentOrElse(id -> terminal.println(
                            calendarSubscriptions.subscribe(SessionPlatform.TELEGRAM, id, pendingSubscription)),
                            () -> terminal.println("Уведомления о матчах не настроены."));
        }
    }
}
