package ru.hits.ai.domain.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import ru.hits.ai.application.enums.NbaTeam;
import ru.hits.ai.domain.entity.calendar.CalendarSchedule;

import java.util.Optional;

public interface CalendarScheduleRepository extends JpaRepository<CalendarSchedule, NbaTeam> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CalendarSchedule> findLockedByTeam(NbaTeam team);
}
