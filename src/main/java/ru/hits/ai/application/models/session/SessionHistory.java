package ru.hits.ai.application.models.session;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import ru.hits.ai.domain.entity.session.SessionMessage;

import java.util.List;

@Getter
@RequiredArgsConstructor
public class SessionHistory {

    private final String modelAlias;
    private final List<SessionMessage> messages;
}
