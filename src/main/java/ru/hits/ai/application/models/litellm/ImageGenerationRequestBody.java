package ru.hits.ai.application.models.litellm;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class ImageGenerationRequestBody {

    private final String model;
    private final String prompt;
    private final String size;
    private final int n;
}
