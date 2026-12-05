package ru.hits.ai.agent.tool.web;

import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Ищет страницы по запросу и возвращает ссылки и фрагменты результатов.
 */
@Slf4j
@Component
public class WebSearchTool implements Tool {

    private static final String SEARCH_URL = "https://html.duckduckgo.com/html/";
    private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    @Override
    public String getName() {
        return "web_search";
    }

    @Override
    public String getDescription() {
        return "Ищет информацию в интернете по запросу. Используй для поиска актуальных сведений, новостей или фактов, которых нет в обучающих данных.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "query", Map.of(
                                "type", "string",
                                "description", "Текст поискового запроса."
                        )
                ),
                "required", java.util.List.of("query"),
                "additionalProperties", false
        );
    }

    @Override
    public String execute(JsonNode arguments, ToolExecutionContext context) {
        log.info("WebSearchTool вызван с аргументами: {}", arguments);

        if (arguments == null || !arguments.has("query")) {
            return "Ошибка: Не указан поисковый запрос (query).";
        }

        String query = arguments.get("query").asText();
        if (query == null || query.trim().isEmpty()) {
            return "Ошибка: Поисковый запрос не может быть пустым.";
        }

        try {
            String encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8);
            String url = SEARCH_URL + "?q=" + encodedQuery;

            var response = Jsoup.connect(url).userAgent(USER_AGENT).timeout(10000).execute();
            Document doc = response.parse();
            if (response.statusCode() == 202 || doc.selectFirst("#challenge-form, .anomaly-modal") != null) {
                return "DuckDuckGo временно не отдал поисковую выдачу. Если известен сайт первоисточника, "
                        + "открой его через web_fetch и проверь поиск на самом сайте.";
            }

            Elements results = doc.select(".result");
            if (results.isEmpty()) {
                return "Поиск не дал результатов (возможно, изменилась верстка страницы или запрос заблокирован).";
            }

            StringBuilder sb = new StringBuilder();
            sb.append("Результаты поиска по запросу: \"").append(query).append("\"\n\n");
            int count = 0;
            for (Element result : results) {
                if (count >= 5) break; // Ограничиваем выдачу пятью результатами

                Element titleLink = result.selectFirst(".result__a");
                Element snippet = result.selectFirst(".result__snippet");

                if (titleLink != null) {
                    String title = titleLink.text();
                    String href = resolveResultUrl(titleLink.absUrl("href"));
                    if (href.isEmpty()) continue;

                    sb.append(count + 1).append(". ").append(title).append("\n");
                    sb.append("   URL: ").append(href).append("\n");
                    if (snippet != null) {
                        sb.append("   ").append(snippet.text()).append("\n");
                    }
                    sb.append("\n");
                    count++;
                }
            }

            if (count == 0) {
                return "Не удалось извлечь результаты из ответа поисковика.";
            }
            log.info("WebSearchTool нашел в интеренете: {}", sb.toString());
            return sb.toString();

        } catch (Exception e) {
            return "Ошибка при выполнении веб-поиска: " + e.getMessage();
        }
    }

    private String resolveResultUrl(String url) {
        try {
            URI result = URI.create(url);
            if ("html.duckduckgo.com".equalsIgnoreCase(result.getHost())
                    || "duckduckgo.com".equalsIgnoreCase(result.getHost())) {
                if ("/l/".equals(result.getPath()) && result.getRawQuery() != null) {
                    for (String parameter : result.getRawQuery().split("&")) {
                        if (parameter.startsWith("uddg=")) {
                            result = URI.create(URLDecoder.decode(parameter.substring("uddg=".length()), StandardCharsets.UTF_8));
                            break;
                        }
                    }
                }
            }
            return result.getHost() != null && ("http".equalsIgnoreCase(result.getScheme())
                    || "https".equalsIgnoreCase(result.getScheme())) ? result.toString() : "";
        } catch (IllegalArgumentException failure) {
            return "";
        }
    }
}