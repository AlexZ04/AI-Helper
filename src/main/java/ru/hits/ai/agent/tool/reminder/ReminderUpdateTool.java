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
 * Меняет содержимое или расписание выбранного напоминания.
 */
@Component
@RequiredArgsConstructor
public class ReminderUpdateTool implements Tool {

    private final ReminderRecipientService recipientService;
    private final ReminderManagementService reminderManagementService;

    @Override
    public String getName() {
        return "reminder_update";
    }

    @Override
    public String getDescription() {
        return "Обновляет поля активного напоминания текущего пользователя. Перед вызовом найди UUID. Передавай только изменяемые поля.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return ReminderToolSupportUtility.buildObjectSchema(ReminderToolSupportUtility.buildUpdateReminderFields(), "id");
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        Optional<String> recipient = recipientService.resolveTelegramUserId(context);
        if (recipient.isEmpty()) {
            return ReminderToolSupportUtility.RECIPIENT_REQUIRED;
        }

        try {
            return reminderManagementService.updateActiveReminder(recipient.get(), ReminderToolSupportUtility.parseReminderId(arguments),
                            ReminderToolSupportUtility.parseReminderPatch(arguments))
                    .map(event -> "Напоминание обновлено. " + ReminderToolSupportUtility.formatReminderSummary(event))
                    .orElse("Активное напоминание не найдено.");
        } catch (IllegalArgumentException failure) {
            return failure.getMessage();
        }
    }
}
