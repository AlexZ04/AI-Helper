package ru.hits.ai.application.utils;

import lombok.experimental.UtilityClass;
import org.springframework.scheduling.support.CronExpression;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;

@UtilityClass
public class ReminderScheduleUtils {

    public Optional<Instant> nextOccurrence(String expression, String timezone, Instant after) {
        return Optional.ofNullable(CronExpression.parse(expression).next(after.atZone(ZoneId.of(timezone))))
                .map(ZonedDateTime::toInstant);
    }
}
