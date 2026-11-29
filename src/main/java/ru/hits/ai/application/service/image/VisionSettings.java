package ru.hits.ai.application.service.image;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Min;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.util.Set;

@Data
@Component
@Validated
@ConfigurationProperties(prefix = "ai-helper.vision")
public class VisionSettings {
    @NotBlank
    private String model = "gpt-5-mini";
    private Set<String> supportedModels = Set.of("gpt-5-mini", "gpt-5-nano", "claude-haiku", "claude-sonnet", "gemini-pro");
    @Min(1)
    private int estimatedTokensPerImage = 8192;

    public String resolveModel(String selectedModel, boolean hasImages) {
        return hasImages && !supportedModels.contains(selectedModel) ? model : selectedModel;
    }
}
