package ru.hits.ai.domain.entity.session;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.Instant;
import java.util.UUID;

/**
 * Хранит сводку истории диалога и границу уже сжатой части.
 */
@Entity
@Table(name = "context_compactions")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class ContextCompaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID sessionId;

    @Column(nullable = false, updatable = false)
    private UUID lastMessageId;

    @Column(nullable = false, updatable = false)
    private long lastSequenceNumber;

    @Column(nullable = false, updatable = false, columnDefinition = "text")
    private String summary;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
