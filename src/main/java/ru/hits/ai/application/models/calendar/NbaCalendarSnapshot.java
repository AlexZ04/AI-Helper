package ru.hits.ai.application.models.calendar;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Map;

@Getter
@RequiredArgsConstructor
public class NbaCalendarSnapshot {

    private final Map<String, NbaCalendarGame> games;
    private final boolean complete;
}
