package ru.hits.ai.infrastructure.calendar;

import net.fortuna.ical4j.data.CalendarBuilder;
import net.fortuna.ical4j.data.ParserException;
import net.fortuna.ical4j.model.Property;
import net.fortuna.ical4j.model.PropertyContainer;
import net.fortuna.ical4j.model.component.VEvent;
import net.fortuna.ical4j.model.property.DateProperty;
import net.fortuna.ical4j.model.property.LastModified;
import net.fortuna.ical4j.model.property.Sequence;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import ru.hits.ai.application.enums.CalendarGameStatus;
import ru.hits.ai.application.enums.NbaTeam;
import ru.hits.ai.application.models.calendar.NbaCalendarGame;
import ru.hits.ai.application.models.calendar.NbaCalendarSnapshot;
import ru.hits.ai.application.utils.TextUtility;

import java.io.IOException;
import java.io.StringReader;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.Temporal;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Преобразует события iCalendar в матчи NBA со временем, соперником и статусом.
 */
@Component
public class NbaIcsParser {

    public static final ZoneId SOURCE_TIMEZONE = ZoneId.of("America/New_York");

    private static final Pattern MATCH_SEPARATOR = Pattern.compile("\\s+(?:@|at|vs\\.?)\\s+", Pattern.CASE_INSENSITIVE);
    private static final Pattern STATUS_MARKER = Pattern.compile(
            "(?i)(?:^\\[?(postponed|rescheduled|cancelled|canceled)\\]?\\s*[:–-]?\\s+)"
                    + "|(?:\\s+\\[(postponed|rescheduled|cancelled|canceled)\\]$)");

    public NbaCalendarSnapshot parseSchedule(NbaTeam team, String content) throws IOException {
        String document = content.startsWith("\uFEFF") ? content.substring(1) : content;
        document = document.strip();
        if (!document.startsWith("BEGIN:VCALENDAR") || !document.endsWith("END:VCALENDAR")) {
            throw new IOException("Не получен полный документ iCalendar.");
        }
        try (var reader = new StringReader(document)) {
            var calendar = new CalendarBuilder().build(reader);
            String method = readPropertyValue(calendar, "METHOD");
            boolean complete = method == null || "PUBLISH".equalsIgnoreCase(method);
            boolean cancellation = "CANCEL".equalsIgnoreCase(method);
            if (!complete && !cancellation && !"REQUEST".equalsIgnoreCase(method) && !"ADD".equalsIgnoreCase(method)) {
                throw new IOException("Неизвестный тип обновления iCalendar.");
            }

            Map<String, NbaCalendarGame> games = new HashMap<>();
            for (VEvent event : calendar.<VEvent>getComponents("VEVENT")) {
                NbaCalendarGame game = parseGameEvent(team, event, cancellation);
                games.merge(game.getExternalId(), game, this::selectLatestGameRevision);
            }
            if (games.isEmpty()) {
                throw new IOException("Календарь не содержит матчей.");
            }
            return new NbaCalendarSnapshot(Map.copyOf(games), complete);
        } catch (ParserException | RuntimeException failure) {
            throw new IOException("Не удалось разобрать расписание iCalendar.", failure);
        }
    }

    private NbaCalendarGame parseGameEvent(NbaTeam team, VEvent event, boolean cancellation) throws IOException {
        String uid = readPropertyValue(event, "UID");
        if (!StringUtils.hasText(uid) || uid.length() > 512 || uid.chars().anyMatch(Character::isISOControl)) {
            throw new IOException("В событии отсутствует корректный UID.");
        }

        String summary = readPropertyValue(event, "SUMMARY");
        CalendarGameStatus status = resolveGameStatus(event, summary, cancellation);
        Temporal start = event.getStartDate().map(DateProperty::getDate).orElse(null);
        if (start == null && status != CalendarGameStatus.CANCELLED && status != CalendarGameStatus.POSTPONED
                && status != CalendarGameStatus.TENTATIVE) {
            throw new IOException("Запланированный матч не содержит даты начала.");
        }
        LocalDate matchDate = start instanceof LocalDate date ? date : null;
        Instant startsAt = matchDate == null ? convertStartToInstant(start) : null;
        int sequence = event.<Sequence>getProperty("SEQUENCE").map(Sequence::getSequenceNo).orElse(0);
        Instant modifiedAt = event.<LastModified>getProperty("LAST-MODIFIED").map(DateProperty::getDate)
                .or(() -> event.getDateStamp().map(DateProperty::getDate)).orElse(Instant.EPOCH);

        return new NbaCalendarGame(uid, extractOpponentFromSummary(team, summary), startsAt, matchDate, status, sequence, modifiedAt);
    }

    private Instant convertStartToInstant(Temporal date) {
        return switch (date) {
            case null -> null;
            case Instant instant -> instant;
            case ZonedDateTime zoned -> zoned.toInstant();
            case OffsetDateTime offset -> offset.toInstant();
            case LocalDateTime local -> local.atZone(SOURCE_TIMEZONE).toInstant();
            default -> throw new IllegalArgumentException("Неизвестный формат даты матча.");
        };
    }

    private CalendarGameStatus resolveGameStatus(VEvent event, String summary, boolean cancellation) {
        if (cancellation) {
            return CalendarGameStatus.CANCELLED;
        }
        String status = readPropertyValue(event, "STATUS");
        CalendarGameStatus standardStatus = parseStatusValue(status);
        if (standardStatus == CalendarGameStatus.CANCELLED) {
            return standardStatus;
        }

        CalendarGameStatus providerStatus = parseStatusValue(readPropertyValue(event, "X-NBA-STATUS"));
        if (providerStatus == null) {
            providerStatus = parseStatusValue(readPropertyValue(event, "X-STATUS"));
        }
        if (providerStatus != null) {
            return providerStatus;
        }
        if (summary != null) {
            var marker = STATUS_MARKER.matcher(summary);
            if (marker.find()) {
                return parseStatusValue(marker.group(1) != null ? marker.group(1) : marker.group(2));
            }
        }
        return standardStatus == null ? CalendarGameStatus.SCHEDULED : standardStatus;
    }

    private CalendarGameStatus parseStatusValue(String status) {
        if (status == null) {
            return null;
        }
        return switch (status.strip().toUpperCase(Locale.ROOT)) {
            case "CANCELLED", "CANCELED" -> CalendarGameStatus.CANCELLED;
            case "POSTPONED" -> CalendarGameStatus.POSTPONED;
            case "RESCHEDULED" -> CalendarGameStatus.RESCHEDULED;
            case "TENTATIVE" -> CalendarGameStatus.TENTATIVE;
            default -> null;
        };
    }

    private String extractOpponentFromSummary(NbaTeam team, String summary) {
        if (!StringUtils.hasText(summary)) {
            return null;
        }
        String[] parts = MATCH_SEPARATOR.split(STATUS_MARKER.matcher(summary.strip()).replaceAll(""), 2);
        if (parts.length != 2) {
            return null;
        }
        String opponent = team.isMatch(parts[0]) ? parts[1] : team.isMatch(parts[1]) ? parts[0] : null;
        if (opponent == null || opponent.isBlank()) {
            return null;
        }
        return TextUtility.limitText(opponent.replaceAll("\\p{Cntrl}", " ").strip(), 255, "…");
    }

    private NbaCalendarGame selectLatestGameRevision(NbaCalendarGame first, NbaCalendarGame second) {
        int sequence = Integer.compare(second.getSequence(), first.getSequence());
        int newest = sequence == 0 ? second.getModifiedAt().compareTo(first.getModifiedAt()) : sequence;
        if (newest == 0 && first.getStatus() == CalendarGameStatus.CANCELLED) {
            return first;
        }
        return newest >= 0 ? second : first;
    }

    private String readPropertyValue(PropertyContainer component, String property) {
        return component.getProperty(property).map(Property::getValue).orElse(null);
    }
}
