package ru.hits.ai.application.models.calendar;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import ru.hits.ai.application.enums.CalendarGameStatus;

import java.time.Instant;
import java.time.LocalDate;

@Getter
@RequiredArgsConstructor
public class NbaCalendarGame {

    private final String externalId;
    private final String opponent;
    private final Instant startsAt;
    private final LocalDate matchDate;
    private final CalendarGameStatus status;
    private final int sequence;
    private final Instant modifiedAt;
}
