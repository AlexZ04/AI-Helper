package ru.hits.ai.application.models.session;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import ru.hits.ai.domain.entity.session.ContextCompaction;
import ru.hits.ai.domain.entity.session.SessionMessage;

import java.util.List;

/**
 * Объединяет сообщения сессии со сводкой сжатой части истории.
 */
@Getter
@RequiredArgsConstructor
public class SessionHistory {

    private final String modelAlias;
    private final ContextCompaction compaction;
    private final long lastSequenceNumber;
    private final List<SessionMessage> messages;
}
