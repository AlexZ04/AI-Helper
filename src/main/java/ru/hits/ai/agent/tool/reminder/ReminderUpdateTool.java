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
public class ReminderUpdateTool implements Tool {

    private final ReminderManagementService reminderManagementService;

    @Override
    public String getName() {
        return "reminder_update";
    }

    @Override
    public String getDescription() {
        return "Update fields of an existing active reminder owned by the current user. Look up the UUID before calling. Omit unchanged fields.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return ReminderToolSupportUtility.buildObjectSchema(ReminderToolSupportUtility.buildUpdateReminderFields(), "id");
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        if (!ReminderToolSupportUtility.hasTelegramRecipient(context)) {
            return "Напоминания доступны из личного чата Telegram.";
        }

        try {
            return reminderManagementService.updateActiveReminder(context.getPlatformUserId(), ReminderToolSupportUtility.parseReminderId(arguments),
                            ReminderToolSupportUtility.parseReminderPatch(arguments))
                    .map(event -> "Напоминание обновлено. " + ReminderToolSupportUtility.formatReminderSummary(event))
                    .orElse("Активное напоминание не найдено.");
        } catch (IllegalArgumentException failure) {
            return failure.getMessage();
        }
    }
}
