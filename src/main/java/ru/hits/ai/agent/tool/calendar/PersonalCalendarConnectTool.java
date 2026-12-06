package ru.hits.ai.agent.tool.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.calendar.PersonalCalendarIdentityService;
import ru.hits.ai.application.service.calendar.PersonalCalendarOAuthService;
import ru.hits.ai.application.utils.CalendarToolSupportUtility;
import ru.hits.ai.client.calendar.PersonalCalendarException;
import tools.jackson.databind.JsonNode;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class PersonalCalendarConnectTool implements Tool {

    private final PersonalCalendarIdentityService identities;
    private final PersonalCalendarOAuthService oauth;

    @Override
    public String getName() {
        return "personal_calendar_connect";
    }

    @Override
    public String getDescription() {
        return "По явной просьбе подключить Google Calendar или выдать новую ссылку создаёт свежую одноразовую OAuth-ссылку. "
                + "Ссылка отправляется пользователю отдельно и не передаётся модели. Предыдущая ссылка становится недействительной. "
                + "Если ссылка истекла, вызывай этот инструмент, не повторяй URL из истории. Не используй для подписки NBA.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return CalendarToolSupportUtility.buildSchema(Map.of());
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        String result;
        try {
            String message = oauth.connectMessage(identities.subject(context));
            context.markPrivateTurn();
            context.addNotification(message);
            result = "Новая ссылка подключения Google Calendar отправлена отдельным сообщением. Она действует 10 минут; используй только её.";
        } catch (PersonalCalendarException failure) {
            result = failure.getMessage();
        } catch (DataIntegrityViolationException failure) {
            result = "Ссылка подключения уже создаётся. Повтори /calendar_connect.";
        }
        context.completeRequest(result);
        return result;
    }
}
