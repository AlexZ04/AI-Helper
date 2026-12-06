package ru.hits.ai.application.processor.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.command.AgentCommandResult;
import ru.hits.ai.application.processor.AgentCommandProcessor;
import ru.hits.ai.application.service.calendar.PersonalCalendarIdentityService;
import ru.hits.ai.application.service.calendar.PersonalCalendarOAuthService;
import ru.hits.ai.client.calendar.PersonalCalendarException;

@Service
@RequiredArgsConstructor
public class CalendarConnectCommandProcessor implements AgentCommandProcessor {

    private final PersonalCalendarIdentityService identities;
    private final PersonalCalendarOAuthService oauth;

    @Override
    public AgentCommands command() {
        return AgentCommands.CALENDAR_CONNECT;
    }

    @Override
    public AgentCommandResult process(SessionPlatform platform, String userId, String arguments) {
        try {
            String url = oauth.connectUrl(identities.subject(platform, userId));
            return new AgentCommandResult("Подключи свой Google Calendar по ссылке:\n" + url
                    + "\n\nСсылка действует 10 минут и привязана к твоему пользователю. Не пересылай её другим людям. "
                    + "Открой её сам и выбери нужный Google-аккаунт.");
        } catch (PersonalCalendarException failure) {
            return new AgentCommandResult(failure.getMessage());
        } catch (org.springframework.dao.DataIntegrityViolationException failure) {
            return new AgentCommandResult("Ссылка подключения уже создаётся. Повтори /calendar_connect.");
        }
    }
}
