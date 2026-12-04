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
    private final String message;

    public MemoryResult(MemoryStatus status, List<MemoryItem> items, Boolean hasMore) {
        this(status, items, hasMore, status == MemoryStatus.ID_NOT_VERIFIED
                ? "Запись не прочитана в текущем запросе. Это техническая проверка ID, а не запрос согласия пользователя. "
                + "Вызови memory_get с тем же id, сверь содержимое с просьбой пользователя и повтори исходный вызов. "
                + "Не запрашивай повторное подтверждение и не создавай новую запись для обхода ошибки."
                : null);
    }

    public static MemoryResult createMemoryResultWithStatus(MemoryStatus status) {
        return new MemoryResult(status, List.of(), null);
    }
}
