package ru.hits.ai.application.models.calendar;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import ru.hits.ai.application.enums.NbaTeam;

import java.time.ZoneId;

/**
 * Передаёт параметры подписки между шагами её оформления.
 */
@Getter
@RequiredArgsConstructor
public class CalendarSubscriptionRequest {

    private final NbaTeam team;
    private final ZoneId timezone;
    private final Integer notifyMinutesBefore;
}
