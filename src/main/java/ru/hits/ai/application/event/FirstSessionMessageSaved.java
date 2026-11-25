package ru.hits.ai.application.event;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.UUID;

@Getter
@RequiredArgsConstructor
public class FirstSessionMessageSaved {

    private final UUID sessionId;
    private final String message;
}
