package ru.hits.ai.application.models.litellm;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class VideoGenerationRequestBody {

    private final String model;
    private final String prompt;
    private final int duration;
    private final String resolution;

    @JsonProperty("aspect_ratio")
    private final String aspectRatio;

    @JsonProperty("generate_audio")
    private final boolean generateAudio;
}
