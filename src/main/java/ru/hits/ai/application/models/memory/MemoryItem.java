package ru.hits.ai.application.models.memory;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.UUID;

@Getter
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MemoryItem {

    private final UUID id;
    private final String content;
    private final Double similarity;
}
