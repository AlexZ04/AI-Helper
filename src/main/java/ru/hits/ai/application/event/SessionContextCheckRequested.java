package ru.hits.ai.application.event;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.UUID;

@Getter
@RequiredArgsConstructor
public class SessionContextCheckRequested {

    private final UUID sessionId;
}
