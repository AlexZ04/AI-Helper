package ru.hits.ai.agent.tool.reminder;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.service.scheduler.ReminderManagementService;
import ru.hits.ai.application.service.scheduler.ReminderRecipientService;
import ru.hits.ai.application.utils.ReminderToolSupportUtility;
import tools.jackson.databind.JsonNode;

import java.util.Map;
import java.util.Optional;

/**
 * Отключает выбранное напоминание пользователя.
 */
@Component
@RequiredArgsConstructor
public class ReminderDisableTool implements Tool {

    private final ReminderRecipientService recipientService;
    private final ReminderManagementService reminderManagementService;

    @Override
    public String getName() {
        return "reminder_disable";
    }

    @Override
    public String getDescription() {
        return "Отключает существующее напоминание текущего пользователя. Перед вызовом найди UUID.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return ReminderToolSupportUtility.buildObjectSchema(Map.of("id", ReminderToolSupportUtility.buildFieldSchema("string", "UUID существующего напоминания.")), "id");
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        Optional<String> recipient = recipientService.resolveTelegramUserId(context);
        if (recipient.isEmpty()) {
            return ReminderToolSupportUtility.RECIPIENT_REQUIRED;
        }

        try {
            return reminderManagementService.disableActiveReminder(recipient.get(), ReminderToolSupportUtility.parseReminderId(arguments))
                    ? "Напоминание отключено." : "Активное напоминание не найдено.";
        } catch (IllegalArgumentException failure) {
            return failure.getMessage();
        }
    }
}
