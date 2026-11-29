package ru.hits.ai.agent.tool.web;

import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.stereotype.Component;
import ru.hits.ai.agent.tool.Tool;
import ru.hits.ai.application.models.tool.ToolExecutionContext;
import tools.jackson.databind.JsonNode;

import java.util.Map;

@Slf4j
@Component
public class WebFetchTool implements Tool {
    @Override
    public String getName() {
        return "web_fetch";
    }

    @Override
    public String getDescription() {
        return "Открывает указанный URL и извлекает текст. Используй для чтения конкретной веб-страницы.";
    }

    @Override
    public Map<String, Object> getParameters() {
        return Map.of(
                "type", "object",
                "properties", Map.of("url", Map.of("type", "string", "description", "Полный URL страницы.")),
                "required", java.util.List.of("url"),
                "additionalProperties", false
        );
    }

    @Override
    public String execute(JsonNode args, ToolExecutionContext ctx) {
        log.info("web_fetch вызван с аргументами: {}", args);
        String url = args.get("url").asText();
        try {
            Document doc = Jsoup.connect(url).userAgent("Mozilla/5.0 ...").timeout(10000).get();
            doc.select("script,style,nav,footer,header").remove();
            String text = doc.body().text();
            return text.length() > 8000 ? text.substring(0, 8000) + "..." : text;
        } catch (Exception e) {
            return "Ошибка загрузки URL: " + e.getMessage();
        }
    }
}