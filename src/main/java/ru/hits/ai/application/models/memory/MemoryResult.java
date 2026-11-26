package ru.hits.ai.application.models.memory;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Getter;
import ru.hits.ai.application.enums.MemoryStatus;

import java.util.List;

@Getter
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MemoryResult {

    private final MemoryStatus status;
    private final List<MemoryItem> items;
    private final Boolean hasMore;

    public static MemoryResult createMemoryResultWithStatus(MemoryStatus status) {
        return new MemoryResult(status, List.of(), null);
    }
}
