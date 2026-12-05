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
import ru.hits.ai.application.enums.CalendarGameStatus;
import ru.hits.ai.application.enums.NbaTeam;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Хранит импортированный матч NBA и его текущий статус.
 */
@Entity
@Table(name = "calendar_events")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class CalendarEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3)
    private NbaTeam team;

    @Column(nullable = false, length = 512, updatable = false)
    private String externalId;

    @Column(length = 255)
    private String opponent;

    private Instant startsAt;

    private LocalDate matchDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CalendarGameStatus status;
}
