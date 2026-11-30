package ru.hits.ai.application.models.litellm;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class SpeechGenerationRequestBody {

    private final String model;
    private final String input;

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private final String voice;

    @JsonProperty("response_format")
    private final String responseFormat;
}
