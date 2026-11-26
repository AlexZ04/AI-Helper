package ru.hits.ai.application.models.litellm;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class EmbeddingRequest {

    private final String model;
    private final String input;
}
