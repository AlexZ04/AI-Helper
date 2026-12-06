package ru.hits.ai.application.models.tool;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.calendar.CalendarSubscriptionRequest;
import ru.hits.ai.application.models.memory.MemoryResult;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.image.ChatImage;
import ru.hits.ai.application.models.audio.GeneratedSpeech;

import java.util.Collections;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Хранит состояние инструментов в рамках одного запроса, включая навыки и созданные вложения.
 */
@RequiredArgsConstructor
public class ToolExecutionContext {

    @Getter
    private final UUID sessionId;

    @Getter
    private final SessionPlatform platform;

    @Getter
    private final String platformUserId;

    private final Set<UUID> verifiedMemoryIds = new HashSet<>();
    private final Map<UUID, String> calendarEventIds = new LinkedHashMap<>();

    public String getOrCreateCalendarEventId(UUID fingerprint) {
        return calendarEventIds.computeIfAbsent(fingerprint, key -> UUID.randomUUID().toString().replace("-", ""));
    }

    @Getter
    private boolean privateTurn;

    @Getter
    private final List<ChatMessageRequest> privateMessages = new ArrayList<>();

    public void markPrivateTurn() {
        privateTurn = true;
    }

    private final Set<String> reviewedMemoryContents = new HashSet<>();

    private final Map<String, String> activeSkills = new LinkedHashMap<>();

    private final List<ChatImage> generatedImages = new ArrayList<>();
    private final List<GeneratedSpeech> generatedSpeech = new ArrayList<>();
    private final List<String> notifications = new ArrayList<>();

    public void addNotification(String notification) {
        notifications.add(notification);
    }

    public List<String> getNotifications() {
        return List.copyOf(notifications);
    }

    public void addGeneratedSpeech(GeneratedSpeech speech) {
        generatedSpeech.add(speech);
    }

    public List<GeneratedSpeech> getGeneratedSpeech() {
        return List.copyOf(generatedSpeech);
    }

    public void addGeneratedImage(ChatImage image) {
        generatedImages.add(image);
    }

    public List<ChatImage> getGeneratedImages() {
        return List.copyOf(generatedImages);
    }

    private final Set<String> pendingProjectInstructions = new HashSet<>();
    private final Set<String> reviewedProjectInstructions = new HashSet<>();

    @Getter
    private boolean memoryChanged;

    @Getter
    @Setter
    private boolean modelPaymentRequired;

    @Getter
    private String finalAnswer;

    @Getter
    @Setter
    private CalendarSubscriptionRequest pendingCalendarSubscription;

    public void completeRequest(String answer) {
        finalAnswer = answer;
    }

    @Setter
    private Consumer<String> progressListener = status -> {};

    public void reportProgress(String status) {
        try {
            progressListener.accept(status);
        } catch (RuntimeException ignored) {
        }
    }

    public boolean hasReviewedProjectInstructions(String instructions) {
        return reviewedProjectInstructions.contains(instructions);
    }

    public void registerProjectInstructions(String instructions) {
        pendingProjectInstructions.add(instructions);
    }

    public void finishToolRound() {
        reviewedProjectInstructions.addAll(pendingProjectInstructions);
        pendingProjectInstructions.clear();
    }

    public ToolExecutionContext(UUID sessionId) {
        this(sessionId, null, null);
    }

    public Map<String, String> getActiveSkills() {
        return Collections.unmodifiableMap(activeSkills);
    }

    public void activateSkill(String name, String content) {
        activeSkills.putIfAbsent(name, content);
    }

    public boolean hasVerifiedMemory(UUID id) {
        return verifiedMemoryIds.contains(id);
    }

    public boolean hasReviewedRelatedMemory(String content) {
        return reviewedMemoryContents.contains(content);
    }

    public void registerMemoryResult(MemoryResult result, String content) {
        switch (result.getStatus()) {
            case RESULTS, ALREADY_EXISTS -> registerMemoryIds(result);
            case POSSIBLE_CONFLICT -> {
                registerMemoryIds(result);
                reviewedMemoryContents.add(content);
            }
            case SAVED, UPDATED, DELETED -> memoryChanged = true;
            default -> {
            }
        }
    }

    private void registerMemoryIds(MemoryResult result) {
        result.getItems().forEach(item -> verifiedMemoryIds.add(item.getId()));
    }
}
