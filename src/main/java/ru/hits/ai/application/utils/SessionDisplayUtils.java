package ru.hits.ai.application.utils;

import lombok.experimental.UtilityClass;
import ru.hits.ai.domain.entity.session.Session;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

@UtilityClass
public class SessionDisplayUtils {

    private final DateTimeFormatter ACTIVITY_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
            .withZone(ZoneId.systemDefault());

    public String format(Session session) {
        return session.getTitle() + " · " + ACTIVITY_TIME.format(session.getUpdatedAt());
    }
}
