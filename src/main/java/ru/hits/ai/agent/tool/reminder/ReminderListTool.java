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
 * Возвращает список напоминаний текущего пользователя.
 */
@Component
@RequiredArgsConstructor
public class ReminderListTool implements Tool {

    private final ReminderRecipientService recipientService;
    private final ReminderManagementService reminderManagementService;

    @Override
    public String getName() {
        return "reminder_list";
    }

    @Override
    public String getDescription() {
        return "Показывает напоминания текущего пользователя в Telegram. Нумерация страниц начинается с 0.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return ReminderToolSupportUtility.buildObjectSchema(Map.of("page", ReminderToolSupportUtility.buildFieldSchema("integer", "Номер страницы, начиная с 0.")));
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        Optional<String> recipient = recipientService.resolveTelegramUserId(context);
        if (recipient.isEmpty()) {
            return ReminderToolSupportUtility.RECIPIENT_REQUIRED;
        }

        try {
            int page = ReminderToolSupportUtility.parsePageNumber(arguments);
            var result = reminderManagementService.listRemindersForRecipient(recipient.get(), page);
            if (result.isEmpty()) {
                return "На этой странице напоминаний нет.";
            }

            String text = String.join("\n", result.getContent().stream().map(ReminderToolSupportUtility::formatReminderSummary).toList());
            return result.hasNext() ? text + "\nСледующая страница: " + (page + 1) : text;
        } catch (IllegalArgumentException failure) {
            return failure.getMessage();
        }
    }
}
