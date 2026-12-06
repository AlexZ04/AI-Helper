package ru.hits.ai.application.service.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.utils.AgentMessageUtils;
import ru.hits.ai.client.calendar.PersonalCalendarException;
import ru.hits.ai.domain.entity.calendar.PersonalCalendarDialog;
import ru.hits.ai.domain.repository.PersonalCalendarDialogRepository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PersonalCalendarDialogService {

    private static final TypeReference<List<Map<String, String>>> MESSAGES_TYPE = new TypeReference<>() {};
    private final PersonalCalendarDialogRepository dialogs;
    private final PersonalCalendarIdentityService identities;
    private final PersonalCalendarTokenCipher cipher;
    private final ObjectMapper objectMapper;

    public void restore(ToolExecutionContext context) {
        String subject;
        try {
            subject = identities.subject(context);
        } catch (PersonalCalendarException failure) {
            return;
        }
        String id = context.getSessionId() + ":" + subject;
        dialogs.findById(id).ifPresent(dialog -> {
            String json = cipher.decrypt(subject, "dialog:" + context.getSessionId(), dialog.getMessagesCiphertext());
            var messages = objectMapper.readValue(json, MESSAGES_TYPE).stream()
                    .map(value -> AgentMessageUtils.createMessage(value.get("role"), value.get("content"))).toList();
            context.getPrivateMessages().addAll(messages);
            context.markPrivateTurn();
        });
    }

    public void save(ToolExecutionContext context, List<ChatMessageRequest> messages) {
        if (!context.isPrivateTurn()) return;
        String subject;
        try {
            subject = identities.subject(context);
        } catch (PersonalCalendarException failure) {
            return;
        }
        List<ChatMessageRequest> history = new ArrayList<>(context.getPrivateMessages());
        history.add(messages.getFirst());
        ChatMessageRequest answer = messages.getLast();
        if ("assistant".equals(answer.getRole()) && answer.getToolCalls() == null) {
            history.add(answer);
        } else {
            history.add(AgentMessageUtils.createMessage("assistant", "Запрос не завершён."));
        }
        var stored = history.subList(Math.max(0, history.size() - 16), history.size()).stream()
                .map(message -> Map.of("role", message.getRole(), "content",
                        message.getContent() == null ? "" : message.getContent())).toList();
        String id = context.getSessionId() + ":" + subject;
        var dialog = dialogs.findById(id).orElseGet(PersonalCalendarDialog::new);
        dialog.setId(id);
        dialog.setSessionId(context.getSessionId());
        dialog.setMessagesCiphertext(cipher.encrypt(subject, "dialog:" + context.getSessionId(), objectMapper.writeValueAsString(stored)));
        dialogs.save(dialog);
    }
}
