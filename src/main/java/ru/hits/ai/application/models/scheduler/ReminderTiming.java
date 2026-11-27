package ru.hits.ai.application.models.scheduler;

import lombok.AllArgsConstructor;
import lombok.Getter;
import ru.hits.ai.application.enums.ReminderScheduleType;

import java.time.Instant;

@Getter
@AllArgsConstructor
public class ReminderTiming {

    private final ReminderScheduleType type;
    private final String timezone;
    private final String cronExpression;
    private final Instant nextOccurrence;
}
