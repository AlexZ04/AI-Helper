package ru.hits.ai.domain.entity.calendar;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;
import ru.hits.ai.application.enums.NbaTeam;
import ru.hits.ai.application.enums.SessionPlatform;

import java.time.Instant;
import java.util.UUID;

/**
 * Связывает пользователя с расписанием команды NBA и настройками уведомлений.
 */
@Entity
@Table(name = "calendar_subscriptions")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class CalendarSubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3)
    private NbaTeam team;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SessionPlatform platform;

    @Column(nullable = false)
    private String platformUserId;

    @Column(nullable = false, length = 64)
    private String timezone;

    private Integer notifyMinutesBefore;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
