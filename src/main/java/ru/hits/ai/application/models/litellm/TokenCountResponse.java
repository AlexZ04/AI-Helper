package ru.hits.ai.application.models.litellm;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class TokenCountResponse {

    @JsonProperty("total_tokens")
    private Integer totalTokens;
}
