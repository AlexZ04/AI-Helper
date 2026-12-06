package ru.hits.ai.agent.tool.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.calendar.PersonalCalendarService;
import ru.hits.ai.application.utils.CalendarToolSupportUtility;
import ru.hits.ai.client.calendar.PersonalCalendarException;
import tools.jackson.databind.JsonNode;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class PersonalCalendarStatusTool implements Tool {

    private final PersonalCalendarToolSupportService support;
    private final PersonalCalendarService calendar;

    @Override
    public String getName() {
        return "personal_calendar_status";
    }

    @Override
    public String getDescription() {
        return "Проверяет подключение личного Google Calendar текущего пользователя и возвращает текущее время с часовым поясом. "
                + "Перед созданием события с относительной датой (завтра, в пятницу) уточни текущее время этим инструментом. "
                + "Если календарь не подключён, сообщи способ настройки. Не запрашивай токены и пароли в чате.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return CalendarToolSupportUtility.buildSchema(Map.of());
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        var denied = support.checkAccess(context);
        if (denied.isPresent()) return denied.get();
        try {
            return calendar.status(context);
        } catch (PersonalCalendarException failure) {
            return failure.getMessage();
        }
    }
}
