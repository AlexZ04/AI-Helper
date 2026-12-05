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
 * Создаёт напоминание с заданным расписанием для текущего пользователя.
 */
@Component
@RequiredArgsConstructor
public class ReminderCreateTool implements Tool {

    private final ReminderRecipientService recipientService;
    private final ReminderManagementService reminderManagementService;

    @Override
    public String getName() {
        return "reminder_create";
    }

    @Override
    public String getDescription() {
        return "Создаёт разовое или повторяющееся напоминание в Telegram для текущего пользователя. Чтобы вычислить относительное время, вызови get_current_time.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return ReminderToolSupportUtility.buildObjectSchema(ReminderToolSupportUtility.buildReminderFields());
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        Optional<String> recipient = recipientService.resolveTelegramUserId(context);
        if (recipient.isEmpty()) {
            return ReminderToolSupportUtility.RECIPIENT_REQUIRED;
        }

        try {
            var reminder = reminderManagementService.createReminder(recipient.get(), ReminderToolSupportUtility.parseReminderPatch(arguments));
            return "Напоминание запланировано. " + ReminderToolSupportUtility.formatReminderSummary(reminder);
        } catch (IllegalArgumentException failure) {
            return failure.getMessage();
        }
    }
}
