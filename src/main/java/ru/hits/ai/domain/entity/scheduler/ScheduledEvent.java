package ru.hits.ai.domain.entity.scheduler;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;
import ru.hits.ai.application.enums.SessionPlatform;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "scheduled_events")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class ScheduledEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SessionPlatform platform;

    @Column(nullable = false)
    private String platformUserId;

    @Column(nullable = false, columnDefinition = "text")
    private String text;

    @Column(nullable = false)
    private Instant nextRunAt;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;
}
