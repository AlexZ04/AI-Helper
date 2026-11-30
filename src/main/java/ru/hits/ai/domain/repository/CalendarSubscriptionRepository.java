package ru.hits.ai.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.hits.ai.application.enums.NbaTeam;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.domain.entity.calendar.CalendarSubscription;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CalendarSubscriptionRepository extends JpaRepository<CalendarSubscription, UUID> {

    Optional<CalendarSubscription> findByPlatformAndPlatformUserIdAndTeam(SessionPlatform platform, String userId,
                                                                           NbaTeam team);

    boolean existsByTeam(NbaTeam team);

    List<CalendarSubscription> findByTeamAndNotifyMinutesBeforeIsNotNull(NbaTeam team);
}
