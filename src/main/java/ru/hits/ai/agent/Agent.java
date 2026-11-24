package ru.hits.ai.agent;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.infrastructure.litellm.LiteLlmClient;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class Agent {

    private final LiteLlmClient liteLlmClient;

    public Optional<String> respond(String message) {
        if (message.isBlank()) {
            return Optional.empty();
        }

        return liteLlmClient.request(message);
    }
}
