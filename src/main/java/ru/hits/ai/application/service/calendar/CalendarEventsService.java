package ru.hits.ai.application.service.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.hits.ai.application.enums.NbaTeam;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.domain.entity.calendar.CalendarEvent;
import ru.hits.ai.domain.entity.calendar.CalendarSchedule;
import ru.hits.ai.domain.repository.CalendarEventRepository;
import ru.hits.ai.domain.repository.CalendarScheduleRepository;
import ru.hits.ai.domain.repository.CalendarSubscriptionRepository;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Подбирает ближайшие матчи команды и показывает их в нужном часовом поясе.
 */
@Service
@RequiredArgsConstructor
public class CalendarEventsService {

    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("dd.MM.uuuu HH:mm xxx");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.uuuu");

    private final CalendarSubscriptionRepository subscriptions;
    private final CalendarScheduleRepository schedules;
    private final CalendarEventRepository events;

    @Transactional(readOnly = true)
    public String renderUpcoming(SessionPlatform platform, String userId, NbaTeam team, ZoneId timezone, int limit) {
        var subscription = subscriptions.findByPlatformAndPlatformUserIdAndTeam(platform, userId, team);
        if (subscription.isEmpty()) {
            return "У вас нет подписки на " + team.getDisplayName() + ".";
        }

        ZoneId displayZone = timezone == null ? ZoneId.of(subscription.get().getTimezone()) : timezone;
        CalendarSchedule schedule = schedules.findById(team).orElseThrow();
        if (schedule.getLastSuccessfulSyncAt() == null) {
            return schedule.getLastError() == null ? "Расписание ещё не загружено."
                    : "Расписание пока недоступно. Источник не ответил или прислал некорректные данные.";
        }

        Instant now = Instant.now();
        List<CalendarEvent> dated = events.findByTeamAndStartsAtGreaterThanEqualOrTeamAndMatchDateGreaterThanEqual(
                        team, now, team, now.atZone(displayZone).toLocalDate())
                .stream().sorted(Comparator.comparing((CalendarEvent event) -> sortTime(event, displayZone))
                        .thenComparing(CalendarEvent::getExternalId))
                .limit(limit).toList();
        List<CalendarEvent> undated = dated.size() < limit
                ? events.findByTeamAndStartsAtIsNullAndMatchDateIsNullOrderById(team, PageRequest.ofSize(limit - dated.size()))
                : List.of();

        var result = new StringBuilder("Матчи ").append(team.getDisplayName()).append(" · ").append(displayZone)
                .append("\nРасписание обновлено ").append(formatTime(schedule.getLastSuccessfulSyncAt(), displayZone));
        if (schedule.getLastError() != null) {
            result.append("\nПоследнее обновление не удалось. Показано сохранённое расписание.");
        }
        if (dated.isEmpty() && undated.isEmpty()) {
            result.append("\nВ расписании пока нет ближайших матчей.");
        }
        Stream.concat(dated.stream(), undated.stream())
                .map(event -> renderEvent(event, displayZone))
                .forEach(line -> result.append("\n").append(line));
        return result.toString();
    }

    private Instant sortTime(CalendarEvent event, ZoneId timezone) {
        return event.getStartsAt() != null ? event.getStartsAt()
                : event.getMatchDate().atStartOfDay(timezone).toInstant();
    }

    private String renderEvent(CalendarEvent event, ZoneId zone) {
        String date = event.getStartsAt() != null ? formatTime(event.getStartsAt(), zone)
                : event.getMatchDate() != null ? DATE_FORMAT.format(event.getMatchDate()) + ", время не объявлено"
                : "дата и время не объявлены";
        switch (event.getStatus()) {
            case CANCELLED, POSTPONED, REMOVED -> {
                if (event.getStartsAt() != null || event.getMatchDate() != null) {
                    date += " (последнее известное время)";
                }
            }
            default -> {
            }
        }
        String opponent = event.getOpponent() == null ? "соперник не объявлен" : event.getOpponent();
        return "• %s · %s · %s".formatted(date, opponent, event.getStatus().getLabel());
    }

    private String formatTime(Instant time, ZoneId zone) {
        return DATE_TIME_FORMAT.format(time.atZone(zone));
    }
}
