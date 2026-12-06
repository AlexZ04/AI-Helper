package ru.hits.ai.application.models.calendar;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.Instant;
import java.time.ZoneId;

@Getter
@AllArgsConstructor
public class PersonalCalendarQuery {

    private final Instant from;
    private final Instant until;
    private final ZoneId timezone;
    private final int limit;
    private final String pageToken;
}
