package ru.hits.ai.application.models.agent;

import lombok.AllArgsConstructor;
import lombok.Getter;
import ru.hits.ai.application.models.image.ChatImage;
import ru.hits.ai.application.models.audio.GeneratedSpeech;
import ru.hits.ai.application.models.calendar.CalendarSubscriptionRequest;

import java.util.List;
import java.util.Optional;

/**
 * Объединяет текст ответа, уведомления и вложения для доставки пользователю.
 */
@Getter
@AllArgsConstructor
public class AgentResponse {

    private final Optional<String> text;
    private final List<String> notifications;
    private final List<ChatImage> images;
    private final List<GeneratedSpeech> speech;
    private final CalendarSubscriptionRequest pendingCalendarSubscription;

    public AgentResponse(Optional<String> text, List<String> notifications) {
        this(text, notifications, List.of(), List.of(), null);
    }
}
