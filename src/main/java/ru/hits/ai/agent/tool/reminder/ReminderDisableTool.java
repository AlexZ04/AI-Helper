package ru.hits.ai.agent.tool.reminder;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.scheduler.ReminderManagementService;
import ru.hits.ai.application.utils.ReminderToolSupportUtility;
import tools.jackson.databind.JsonNode;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class ReminderDisableTool implements Tool {

    private final ReminderManagementService reminderManagementService;

    @Override
    public String getName() {
        return "reminder_disable";
    }

    @Override
    public String getDescription() {
        return "Disable an existing reminder owned by the current user. Look up the UUID before calling.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return ReminderToolSupportUtility.buildObjectSchema(Map.of("id", ReminderToolSupportUtility.buildFieldSchema("string", "Existing reminder UUID.")), "id");
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        if (!ReminderToolSupportUtility.hasTelegramRecipient(context)) {
            return "Напоминания доступны из личного чата Telegram.";
        }

        try {
            return reminderManagementService.disableActiveReminder(context.getPlatformUserId(), ReminderToolSupportUtility.parseReminderId(arguments))
                    ? "Напоминание отключено." : "Активное напоминание не найдено.";
        } catch (IllegalArgumentException failure) {
            return failure.getMessage();
        }
    }
}
