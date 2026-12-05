package ru.hits.ai.domain.entity.session;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ru.hits.ai.application.enums.MessageRole;

import java.time.Instant;
import java.util.UUID;

/**
 * Хранит сообщение диалога, его порядковый номер и данные вызова инструмента.
 */
@Entity
@Table(name = "messages")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class SessionMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private Session session;

    @Column(nullable = false, updatable = false)
    private long sequenceNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private MessageRole role;

    @Column(length = 64, updatable = false)
    private String modelAlias;

    @Column(columnDefinition = "text")
    private String content;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String images;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String toolCalls;

    private String toolCallId;

    @Column(columnDefinition = "text")
    private String reasoningContent;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String reasoningDetails;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
