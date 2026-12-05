package ru.hits.ai.application.service.scheduler;

import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.ReminderScheduleType;
import ru.hits.ai.application.models.scheduler.ReminderPatch;
import ru.hits.ai.application.models.scheduler.ReminderTiming;
import ru.hits.ai.application.utils.ReminderScheduleUtils;
import ru.hits.ai.domain.entity.scheduler.ScheduledEvent;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Locale;

/**
 * Проверяет параметры напоминания и вычисляет ближайшее время срабатывания.
 */
@Service
public class ReminderScheduleResolver {

    public ReminderTiming resolveSchedule(ReminderPatch patch, ScheduledEvent current, Instant now) {
        try {
            return resolveScheduleByType(patch, current, now);
        } catch (DateTimeException failure) {
            throw new IllegalArgumentException("Проверь дату, локальное время и часовой пояс напоминания.");
        }
    }

    private ReminderTiming resolveScheduleByType(ReminderPatch patch, ScheduledEvent current, Instant now) {
        ReminderScheduleType type = patch.getScheduleType() == null
                ? current.getScheduleType() : ReminderScheduleType.valueOf(patch.getScheduleType().toUpperCase(Locale.ROOT));
        if (type == ReminderScheduleType.ONCE) {
            return resolveOneTimeSchedule(patch, current, now);
        }

        boolean sameType = type == current.getScheduleType();
        String timezone = patch.getTimezone() == null && sameType ? current.getTimezone() : patch.getTimezone();
        if (timezone == null || timezone.length() > 64 || !ZoneId.getAvailableZoneIds().contains(timezone)) {
            throw new IllegalArgumentException("Для повторяющегося напоминания укажи часовой пояс IANA, например Asia/Tomsk.");
        }
        if (patch.getScheduledAt() != null) {
            throw new IllegalArgumentException("Для повторяющегося расписания укажи local_time или cron_expression.");
        }

        String oldCron = sameType ? current.getCronExpression() : null;
        if (type == ReminderScheduleType.CRON && (patch.getLocalTime() != null || patch.getDayOfWeek() != null)
                || type != ReminderScheduleType.CRON && patch.getCronExpression() != null
                || type == ReminderScheduleType.DAILY && patch.getDayOfWeek() != null) {
            throw new IllegalArgumentException("Поля времени должны соответствовать типу расписания.");
        }
        String cron = type == ReminderScheduleType.CRON
                ? (patch.getCronExpression() == null ? oldCron : patch.getCronExpression().strip())
                : buildDailyOrWeeklyCron(type, patch, oldCron);

        if (cron == null || cron.length() > 128 || !cron.matches("0(?:\\s+\\S+){5}")) {
            throw new IllegalArgumentException("Укажи cron из шести полей с 0 в поле секунд.");
        }
        Instant first = ReminderScheduleUtils.nextOccurrence(cron, timezone, now)
                .orElseThrow(() -> new IllegalArgumentException("У расписания нет будущих запусков."));

        return new ReminderTiming(type, timezone, cron, first);
    }

    private ReminderTiming resolveOneTimeSchedule(ReminderPatch patch, ScheduledEvent current, Instant now) {
        if (patch.getLocalTime() != null || patch.getDayOfWeek() != null || patch.getCronExpression() != null) {
            throw new IllegalArgumentException("Для разового напоминания используй scheduled_at с UTC-смещением.");
        }

        if (patch.getScheduledAt() == null) {
            if (current.getScheduleType() != ReminderScheduleType.ONCE || current.getPlannedRunAt() == null
                    || !current.getPlannedRunAt().isAfter(now)) {
                throw new IllegalArgumentException("Укажи будущую дату и время с UTC-смещением.");
            }
            return new ReminderTiming(ReminderScheduleType.ONCE,
                    patch.getTimezone() == null ? current.getTimezone() : ZoneId.of(patch.getTimezone()).getId(),
                    null, current.getPlannedRunAt());
        }

        OffsetDateTime time;
        try {
            time = OffsetDateTime.parse(patch.getScheduledAt());
        } catch (DateTimeException failure) {
            throw new IllegalArgumentException("Укажи время в ISO 8601 с UTC-смещением.");
        }
        if (time.getYear() > 9999 || !time.toInstant().isAfter(now)) {
            throw new IllegalArgumentException("Укажи дату и время напоминания в будущем.");
        }
        String zone = patch.getTimezone() == null ? time.getOffset().getId() : ZoneId.of(patch.getTimezone()).getId();
        return new ReminderTiming(ReminderScheduleType.ONCE, zone, null, time.toInstant());
    }

    private String buildDailyOrWeeklyCron(ReminderScheduleType type, ReminderPatch patch, String oldCron) {
        String[] old = oldCron == null ? null : oldCron.split(" ");
        if (patch.getLocalTime() == null && old == null) {
            throw new IllegalArgumentException("Укажи local_time в формате HH:mm.");
        }

        LocalTime time = patch.getLocalTime() == null
                ? LocalTime.of(Integer.parseInt(old[2]), Integer.parseInt(old[1])) : LocalTime.parse(patch.getLocalTime());
        if (time.getSecond() != 0 || time.getNano() != 0) {
            throw new IllegalArgumentException("Укажи local_time с точностью до минуты.");
        }

        String day = "*";
        if (type == ReminderScheduleType.WEEKLY) {
            if (patch.getDayOfWeek() == null && old == null) {
                throw new IllegalArgumentException("Укажи день недели от MONDAY до SUNDAY.");
            }
            day = patch.getDayOfWeek() == null ? old[5]
                    : DayOfWeek.valueOf(patch.getDayOfWeek().toUpperCase(Locale.ROOT)).name().substring(0, 3);
        }
        return "0 %d %d * * %s".formatted(time.getMinute(), time.getHour(), day);
    }
}
