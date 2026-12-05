package ru.hits.ai.domain.entity.scheduler;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;
import ru.hits.ai.application.enums.ReminderContentType;
import ru.hits.ai.application.enums.ReminderScheduleType;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.domain.entity.calendar.CalendarEvent;

import java.time.Instant;
import java.util.UUID;

/**
 * Задаёт содержимое, получателя и время срабатывания напоминания.
 */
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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "calendar_event_id", updatable = false)
    private CalendarEvent calendarEvent;

    @Column(nullable = false, columnDefinition = "text")
    private String text;

    @Column(nullable = false)
    private Instant nextRunAt;

    @Column(nullable = false)
    private Instant plannedRunAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ReminderScheduleType scheduleType = ReminderScheduleType.ONCE;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ReminderContentType contentType = ReminderContentType.TEXT;

    @Column(length = 128)
    private String cronExpression;

    @Column(nullable = false, length = 64)
    private String timezone = "UTC";

    private String title;

    @Column(columnDefinition = "text")
    private String prompt;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;
}
