package ru.hits.ai.application.models.litellm;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.ToString;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ImageGenerationData {

    @ToString.Exclude
    @JsonProperty("b64_json")
    private String base64;

    @ToString.Exclude
    private String url;
}
