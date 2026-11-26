package ru.hits.ai.application.service.memory;

import jakarta.validation.constraints.*;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Data
@Component
@Validated
@ConfigurationProperties(prefix = "ai-helper.memory")
public class MemorySettings {

    @NotBlank
    @Size(max = 128)
    private String embeddingModel;

    @NotBlank
    @Size(max = 128)
    private String embeddingModelId;

    @Min(1)
    @Max(4000)
    private int maxContentLength;

    @Min(1)
    @Max(20)
    private int defaultResultLimit;

    @Min(1)
    @Max(20)
    private int maxResultLimit;

    @DecimalMin("0.0")
    @DecimalMax("1.0")
    private double minSearchSimilarity;

    @DecimalMin("0.0")
    @DecimalMax("1.0")
    private double relatedSimilarity;
}
