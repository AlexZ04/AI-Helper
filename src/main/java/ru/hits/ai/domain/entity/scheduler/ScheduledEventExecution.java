package ru.hits.ai.domain.entity.scheduler;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;
import ru.hits.ai.application.enums.ScheduledExecutionStatus;
import ru.hits.ai.application.enums.SessionPlatform;

import java.time.Instant;
import java.util.UUID;

/**
 * Фиксирует результат отправки напоминания для конкретного времени срабатывания.
 */
@Entity
@Table(name = "scheduled_event_executions")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class ScheduledEventExecution {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false, updatable = false)
    private ScheduledEvent event;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32, updatable = false)
    private SessionPlatform platform;

    @Column(nullable = false, updatable = false)
    private String platformUserId;

    @Column(nullable = false, updatable = false)
    private Instant scheduledAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ScheduledExecutionStatus status;

    @Column(nullable = false)
    private int attemptCount;

    @Column(columnDefinition = "text")
    private String errorMessage;

    private Instant executedAt;

    @Column(columnDefinition = "text")
    private String deliveryText;
}
