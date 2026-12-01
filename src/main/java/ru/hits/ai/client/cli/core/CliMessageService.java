package ru.hits.ai.client.cli.core;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ru.hits.ai.agent.Agent;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.agent.AgentResponse;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.service.session.SessionService;
import ru.hits.ai.client.cli.settings.CliSettings;
import ru.hits.ai.client.telegram.settings.TelegramMessages;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CliMessageService {

    private static final String REQUEST_STATUS = "Обрабатываю запрос";

    private final CliInputService inputService;
    private final CliOutputService outputService;
    private final SessionService sessionService;
    private final Agent agent;

    public void respond(CliTerminal terminal, String text) {
        ChatMessageRequest input;
        try {
            input = inputService.read(text);
        } catch (IllegalArgumentException failure) {
            terminal.println(failure.getMessage());
            return;
        }

        UUID sessionId = sessionService.getOrCreateActiveSession(SessionPlatform.CLI, CliSettings.USER_ID);
        AgentResponse response;
        try {
            terminal.showProgress(REQUEST_STATUS);
            response = agent.respondWithNotifications(sessionId, input, SessionPlatform.CLI, CliSettings.USER_ID,
                    terminal::showProgress);
        } catch (RuntimeException failure) {
            log.warn("Ошибка обработки запроса CLI: {}", failure.getClass().getSimpleName());
            terminal.stopProgress();
            terminal.println(TelegramMessages.AGENT_UNAVAILABLE);
            return;
        }
        terminal.stopProgress();

        response.getNotifications().forEach(terminal::printNotice);
        response.getText().ifPresentOrElse(terminal::printMarkdown,
                () -> terminal.println(TelegramMessages.AGENT_UNAVAILABLE));
        outputService.saveImages(response.getImages()).forEach(terminal::println);
        outputService.saveSpeech(response.getSpeech()).forEach(terminal::println);
    }
}
