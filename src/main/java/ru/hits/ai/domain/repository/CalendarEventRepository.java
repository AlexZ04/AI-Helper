package ru.hits.ai.domain.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.hits.ai.application.enums.NbaTeam;
import ru.hits.ai.application.enums.CalendarGameStatus;
import ru.hits.ai.domain.entity.calendar.CalendarEvent;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface CalendarEventRepository extends JpaRepository<CalendarEvent, UUID> {

    List<CalendarEvent> findByTeam(NbaTeam team);

    List<CalendarEvent> findByTeamAndStartsAtAfterAndStatusIn(
            NbaTeam team, Instant now, Collection<CalendarGameStatus> statuses);

    List<CalendarEvent> findByTeamAndStartsAtGreaterThanEqualOrTeamAndMatchDateGreaterThanEqual(
            NbaTeam timedTeam, Instant now, NbaTeam dateOnlyTeam, LocalDate today);

    List<CalendarEvent> findByTeamAndStartsAtIsNullAndMatchDateIsNullOrderById(
            NbaTeam team, Pageable pageable);
}
