package ru.hits.ai.client.mcp;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.util.List;

@Data
@Component
@Validated
@ConfigurationProperties(prefix = "ai-helper.mcp")
public class McpSettings {

    private boolean enabled;

    private long reconnectDelaySeconds = 300;

    private long requestTimeoutSeconds = 20;

    @Valid
    private List<Server> servers = List.of();

    @Data
    public static class Server {

        @NotBlank
        private String name;

        @NotBlank
        private String url;

        @Min(1)
        private Integer requestTimeoutSeconds;
    }
}
