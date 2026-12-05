package ru.hits.ai.infrastructure.smarthome;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import ru.hits.ai.application.models.smarthome.YandexScenario;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Получает список готовых сценариев умного дома Яндекса и запускает выбранный сценарий.
 */
@Slf4j
@Service
public class YandexSmartHomeService {

    @Value("${ai-helper.yandex-smart-home.base-url}")
    private String baseUrl;

    @Value("${ai-helper.yandex-smart-home.scenarios-path}")
    private String scenariosPath;

    @Value("${ai-helper.yandex-smart-home.run-scenario-path}")
    private String runScenarioPath;


    @Value("${ai-helper.yandex-smart-home.token}")
    private String token;

    private RestClient client;

    @PostConstruct
    void initialize() {
        if (!StringUtils.hasText(token)) {
            return;
        }

        var httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        client = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .defaultHeaders(headers -> {
                    headers.setBearerAuth(token.strip());
                    headers.setAccept(List.of(MediaType.APPLICATION_JSON));
                })
                .build();
    }

    public List<YandexScenario> listScenarios() throws IOException {
        JsonNode scenarios = request(HttpMethod.GET, scenariosPath).path("scenarios");
        if (!scenarios.isArray()) {
            throw new IOException("Яндекс не вернул список сценариев.");
        }

        List<YandexScenario> result = new ArrayList<>();
        for (JsonNode scenario : scenarios) {
            String id = scenario.path("id").asString(null);
            String name = scenario.path("name").asString(null);
            JsonNode active = scenario.path("is_active");
            if (!StringUtils.hasText(id) || !StringUtils.hasText(name) || !active.isBoolean()) {
                throw new IOException("Яндекс вернул некорректные данные сценария.");
            }
            result.add(new YandexScenario(id, name, active.asBoolean()));
        }
        return List.copyOf(result);
    }

    public String runScenario(String scenarioName) throws IOException {
        if (!StringUtils.hasText(scenarioName)) {
            return "Укажите название сценария.";
        }

        List<YandexScenario> matches = listScenarios().stream()
                .filter(scenario -> scenario.getName().strip().equalsIgnoreCase(scenarioName.strip()))
                .toList();
        if (matches.isEmpty()) {
            return "Сценарий с таким названием не найден.";
        }
        if (matches.size() > 1) {
            return "Найдено несколько сценариев с таким названием. "
                    + "Переименуйте один из них в приложении Яндекса и повторите запрос.";
        }

        YandexScenario scenario = matches.getFirst();
        if (!scenario.isActive()) {
            return "Сценарий отключён в приложении Яндекса.";
        }

        request(HttpMethod.POST, runScenarioPath, scenario.getId());
        return "Яндекс подтвердил запуск сценария «" + scenario.getName() + "».";
    }

    private JsonNode request(HttpMethod method, String path, Object... uriVariables) throws IOException {
        if (client == null) {
            throw new IOException("Интеграция с умным домом Яндекса не настроена.");
        }

        boolean launch = HttpMethod.POST.equals(method);
        try {
            var reply = client.method(method)
                    .uri(path, uriVariables)
                    .retrieve()
                    .toEntity(JsonNode.class);

            if (!reply.getStatusCode().is2xxSuccessful()) {
                throw returnHttpError(reply.getStatusCode().value(), method, launch);
            }
            JsonNode response = reply.getBody();
            if (response != null) {
                String requestId = response.path("request_id").asString("");
                if (requestId.matches("[A-Za-z0-9_-]{1,128}")) {
                    log.debug("Запрос к API умного дома Яндекса: method={}, requestId={}", method, requestId);
                }
                if ("ok".equals(response.path("status").asString(null))) {
                    return response;
                }
            }
        } catch (RestClientResponseException failure) {
            throw returnHttpError(failure.getStatusCode().value(), method, launch);
        } catch (RestClientException | HttpMessageConversionException failure) {
            log.warn("Ошибка обращения к API умного дома Яндекса: method={}, type={}", method,
                    failure.getClass().getSimpleName());
        }
        throw new IOException(launch
                ? "Яндекс не подтвердил запуск сценария. Проверьте его состояние перед повторным запуском."
                : "Не удалось получить список сценариев от Яндекса.");
    }

    private IOException returnHttpError(int status, HttpMethod method, boolean launch) {
        log.warn("API умного дома Яндекса вернул HTTP {} на {}", status, method);
        return new IOException(describeHttpError(status, launch));
    }

    private String describeHttpError(int status, boolean launch) {
        if (status == 401 || status == 403) {
            return "Яндекс отклонил авторизацию. Проверьте OAuth-токен и права iot:view и iot:control.";
        }
        if (launch && status == 404) {
            return "Сценарий больше недоступен в Яндексе.";
        }
        return launch
                ? "Яндекс не подтвердил запуск сценария (HTTP " + status + ")."
                : "Не удалось получить список сценариев от Яндекса (HTTP " + status + ").";
    }
}
