package ru.hits.ai.application.models.tool;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import ru.hits.ai.application.models.memory.MemoryResult;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@RequiredArgsConstructor
public class ToolExecutionContext {

    @Getter
    private final UUID sessionId;
    private final Set<UUID> verifiedMemoryIds = new HashSet<>();
    private final Set<String> reviewedMemoryContents = new HashSet<>();

    @Getter
    private boolean memoryChanged;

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
