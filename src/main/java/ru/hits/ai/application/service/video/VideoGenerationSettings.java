package ru.hits.ai.application.service.video;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.List;

@Data
@Component
@Validated
@ConfigurationProperties(prefix = "ai-helper.video-generation")
public class VideoGenerationSettings {

    @NotBlank
    private String model;

    @NotBlank
    private String resolution;

    @Min(1)
    private int defaultDuration;

    @NotEmpty
    private List<@Min(1) Integer> durations;

    @NotEmpty
    private List<@NotBlank String> aspectRatios;

    @NotNull
    private Duration maxWait;

    @Min(1)
    private int maxDeliveryAttempts;
}
