package ru.hits.ai.agent.tool.web;

import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import ru.hits.ai.application.utils.TextUtility;
import tools.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Читает веб-страницу и извлекает её содержимое, ссылки и поля поисковых форм.
 */
@Slf4j
@Component
public class WebFetchTool implements Tool {

    private static final int MAX_TEXT_LENGTH = 8000;
    private static final int MAX_LINKS = 40;
    private static final int MAX_URL_LENGTH = 500;

    @Override
    public String getName() {
        return "web_fetch";
    }

    @Override
    public String getDescription() {
        return "Открывает веб-страницу и возвращает текст, ссылки и параметры поисковых GET-форм.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "url", Map.of("type", "string", "description", "Полный URL страницы или адрес формы GET."),
                        "query_parameters", Map.of("type", "object",
                                "description", "Параметры формы GET. Передай точные имена полей, включая скобки, "
                                        + "и обычные значения без URL-кодирования.",
                                "additionalProperties", Map.of("type", "string"))),
                "required", List.of("url"),
                "additionalProperties", false
        );
    }

    @Override
    public String execute(JsonNode args, ToolExecutionContext ctx) {
        log.info("web_fetch вызван с аргументами: {}", args);
        String url = args.path("url").asString("");
        if (url.isBlank()) {
            return "Укажи URL страницы.";
        }

        Map<String, String> parameters = new LinkedHashMap<>();
        JsonNode query = args.path("query_parameters");
        if (!query.isMissingNode()) {
            if (!query.isObject()) {
                return "Параметры формы GET должны быть объектом со строковыми значениями.";
            }
            for (var parameter : query.properties()) {
                if (parameter.getKey().isBlank() || !parameter.getValue().isString()) {
                    return "Передай имена и значения параметров формы GET строками.";
                }
                parameters.put(parameter.getKey(), parameter.getValue().asString());
            }
        }

        try {
            Document doc = Jsoup.connect(url).userAgent("Mozilla/5.0 ...").timeout(10000).data(parameters).get();
            return formatPage(doc);
        } catch (Exception e) {
            return "Ошибка загрузки URL: " + e.getMessage();
        }
    }

    private String formatPage(Document document) {
        Map<String, String> links = new LinkedHashMap<>();
        collectLinks(document.select(".pagination a[href], a[rel=next][href], a[rel=prev][href]"), links);
        collectLinks(document.select("main a[href], article a[href], table a[href]"), links);
        collectLinks(document.select("body a[href]"), links);

        var output = new StringBuilder();
        for (Element form : document.select("form[action]").stream().limit(4).toList()) {
            appendGetForm(output, form);
        }
        if (!links.isEmpty()) {
            output.append("Ссылки на странице:\n");
            links.forEach((url, title) -> output.append("- ").append(title).append(" — ").append(url).append('\n'));
        }

        document.select("script,style,form,nav,footer,header").remove();
        String text = document.body().text();
        output.append("\nТекст страницы:\n").append(TextUtility.limitText(text, MAX_TEXT_LENGTH, "…"));
        return output.toString();
    }

    private void collectLinks(Iterable<Element> anchors, Map<String, String> links) {
        for (Element anchor : anchors) {
            if (links.size() >= MAX_LINKS) {
                return;
            }
            String url = anchor.absUrl("href");
            if (anchor.hasText() && isWebUrl(url) && !anchor.attr("href").startsWith("#")) {
                String title = TextUtility.limitText(anchor.text(), 100, "…");
                links.merge(url, title, (first, second) -> second.length() > first.length() ? second : first);
            }
        }
    }

    private void appendGetForm(StringBuilder output, Element form) {
        if (form.hasAttr("method") && !"get".equalsIgnoreCase(form.attr("method"))) {
            return;
        }
        String action = form.absUrl("action");
        if (!isWebUrl(action)) {
            return;
        }
        Map<String, String> fields = new LinkedHashMap<>();
        for (Element field : form.select("input[name]:not([type=hidden]):not([type=submit]), select[name], textarea[name]")) {
            String name = field.attr("name");
            if (!name.isBlank() && name.length() <= 120) {
                fields.putIfAbsent(name, TextUtility.limitText(field.attr("placeholder").strip(), 120, "…"));
            }
            if (fields.size() == 16) {
                break;
            }
        }
        if (!fields.isEmpty()) {
            output.append("Форма GET ").append(action).append("\nПараметры для query_parameters:\n");
            fields.forEach((name, hint) -> {
                output.append("- ").append(name);
                if (!hint.isBlank()) {
                    output.append(" — ").append(hint);
                }
                output.append('\n');
            });
            output.append('\n');
        }
    }

    private boolean isWebUrl(String url) {
        return url.length() <= MAX_URL_LENGTH && (url.startsWith("https://") || url.startsWith("http://"));
    }
}