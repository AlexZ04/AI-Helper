package ru.hits.ai.application.models.litellm;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import lombok.ToString;
import tools.jackson.databind.JsonNode;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class VideoGenerationResponse {

    private String id;
    private String status;
    private JsonNode error;

    @ToString.Exclude
    private List<String> urls;
}
