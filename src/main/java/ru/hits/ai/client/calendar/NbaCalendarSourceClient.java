package ru.hits.ai.client.calendar;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import ru.hits.ai.application.enums.NbaTeam;
import ru.hits.ai.application.models.calendar.NbaCalendarSnapshot;
import ru.hits.ai.infrastructure.calendar.NbaIcsParser;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * Загружает календарь выбранной команды NBA в формате iCalendar.
 */
@Component
@RequiredArgsConstructor
public class NbaCalendarSourceClient {

    private static final int MAX_FEED_BYTES = 2 * 1024 * 1024;

    private final NbaIcsParser parser;

    @Value("${ai-helper.calendar.nba-source-base-url}")
    private String nbaSourceBaseUrl;

    @Value("${ai-helper.calendar.dallas-source-url}")
    private String dallasSourceUrl;

    public NbaCalendarSnapshot fetch(NbaTeam team) throws IOException {
        URI source = URI.create(team == NbaTeam.DAL ? dallasSourceUrl
                : nbaSourceBaseUrl.replaceFirst("/+$", "") + "/" + team.getCalendarSlug() + ".ics");
        if (!"https".equalsIgnoreCase(source.getScheme()) || source.getHost() == null || source.getUserInfo() != null) {
            throw new IOException("Источник расписания должен использовать HTTPS.");
        }

        var connection = (HttpURLConnection) source.toURL().openConnection();
        connection.setConnectTimeout(5_000);
        connection.setReadTimeout(10_000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("Accept", "text/calendar, application/octet-stream");
        connection.setRequestProperty("User-Agent", "AI-Helper/1.0");
        try {
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("Источник расписания вернул HTTP " + status + ".");
            }
            try (var input = connection.getInputStream()) {
                byte[] bytes = input.readNBytes(MAX_FEED_BYTES + 1);
                if (bytes.length > MAX_FEED_BYTES) {
                    throw new IOException("Расписание превышает допустимый размер.");
                }
                String content = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
                return parser.parseSchedule(team, content);
            }
        } finally {
            connection.disconnect();
        }
    }
}
