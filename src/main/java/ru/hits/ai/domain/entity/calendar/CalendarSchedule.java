package ru.hits.ai.domain.entity.calendar;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;
import ru.hits.ai.application.enums.NbaTeam;

import java.time.Instant;

/**
 * Хранит состояние синхронизации расписания команды NBA.
 */
@Entity
@Table(name = "calendar_schedules")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class CalendarSchedule {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 3)
    private NbaTeam team;

    private Instant lastAttemptAt;
    private Instant lastSuccessfulSyncAt;

    @Column(length = 128)
    private String lastError;
}
