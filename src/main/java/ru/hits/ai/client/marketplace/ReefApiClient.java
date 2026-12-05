package ru.hits.ai.client.marketplace;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import ru.hits.ai.application.enums.ReefMarketplace;
import ru.hits.ai.application.utils.TextUtility;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.SocketTimeoutException;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Запрашивает каталог, карточки и доступные отзывы маркетплейсов через ReefAPI.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReefApiClient {

    private static final int MAX_DETAILS_CHECKS = 8;
    private static final int MAX_CHARACTERISTICS = 12;
    private static final int MAX_REVIEWS = 3;
    private static final int MAX_REVIEW_TEXT_LENGTH = 350;
    private static final String TRUNCATION_MARK = "…";

    private final ObjectMapper objectMapper;

    @Value("${ai-helper.reef-api.base-url}")
    private String baseUrl;

    @Value("${ai-helper.reef-api.key}")
    private String apiKey;

    @Value("${ai-helper.reef-api.read-timeout-seconds}")
    private long readTimeoutSeconds;

    private RestClient client;

    @PostConstruct
    void initialize() {
        if (!StringUtils.hasText(apiKey)) {
            return;
        }

        var httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        var factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(readTimeoutSeconds));
        client = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .defaultHeader("x-api-key", apiKey.strip())
                .build();
    }

    public ObjectNode searchProduct(ReefMarketplace marketplace, String query, BigDecimal maxPrice, int limit) throws IOException {
        var params = objectMapper.createObjectNode().put("query", query);
        if (marketplace == ReefMarketplace.WILDBERRIES) {
            params.put("country", "ru");
        }

        if (maxPrice != null) {
            BigDecimal sourceMaxPrice = marketplace == ReefMarketplace.YANDEX_MARKET
                    ? maxPrice.setScale(0, RoundingMode.CEILING) : maxPrice;
            params.put("price_max", sourceMaxPrice);
        }

        JsonNode response = request(marketplace, "search", params);
        JsonNode rows = response.path("data").path("results");
        if (!rows.isArray()) {
            throw new IOException("ReefAPI не вернул список товаров.");
        }

        var result = createMarketplaceResult(marketplace, response);
        var offers = result.putArray("offers");
        copyText(response.path("meta"), "fetched_at", result, "search_fetched_at", 64);
        Set<String> seenIds = new HashSet<>();
        int checkedDetails = 0;

        for (JsonNode row : rows) {
            String id = row.path(marketplace.getProductIdField()).asString("");
            String title = getProductTitle(marketplace, row);
            if (!id.matches("[1-9][0-9]{0,18}") || !StringUtils.hasText(title) || !seenIds.add(id)) {
                continue;
            }

            var offer = createOffer(marketplace, row, id, title);
            if (!fitsBudget(offer, maxPrice) && offer.has("price")) {
                continue;
            }

            boolean enrich = !result.has("warning") && checkedDetails < MAX_DETAILS_CHECKS;
            if (enrich) {
                checkedDetails++;
                try {
                    var details = requestProductDetails(marketplace, id);
                    copyProductDetails(marketplace, id, details, readProduct(details), offer);
                    if (marketplace.supportsReviews() && fitsBudget(offer, maxPrice)) {
                        loadReviews(marketplace, id, offer);
                    }
                } catch (IOException failure) {
                    result.put("warning", "Часть карточек или отзывов недоступна. " + failure.getMessage());
                }
            }
            if (fitsBudget(offer, maxPrice)) {
                offers.add(offer);
                if (offers.size() == limit) {
                    break;
                }
            }
        }
        if (offers.isEmpty()) {
            result.put("message", maxPrice == null ? "На первой странице выдачи не найдено карточек."
                    : "На первой странице выдачи не найдено предложений с подтверждённой ценой в пределах бюджета.");
        }
        return result;
    }

    public ObjectNode productDetails(ReefMarketplace marketplace, String id, String canonicalUrl) throws IOException {
        JsonNode response = requestProductDetails(marketplace, id);
        JsonNode product = readProduct(response);
        String title = getProductTitle(marketplace, product);
        if (!id.equals(product.path(marketplace.getProductIdField()).asString("")) || !StringUtils.hasText(title)) {
            throw new IOException("ReefAPI не подтвердил карточку с артикулом " + id + ".");
        }

        var result = createMarketplaceResult(marketplace, response);
        var offer = createOffer(marketplace, product, id, title);
        if (!offer.has("url")) {
            offer.put("url", canonicalUrl);
        }
        copyProductDetails(marketplace, id, response, product, offer);
        result.set("offer", offer);

        if (marketplace.supportsReviews()) {
            try {
                loadReviews(marketplace, id, offer);
            } catch (IOException failure) {
                result.put("warning", "Карточка получена, но тексты отзывов недоступны. " + failure.getMessage());
            }
        }
        return result;
    }

    private ObjectNode createMarketplaceResult(ReefMarketplace marketplace, JsonNode response) {
        var result = objectMapper.createObjectNode().put("marketplace", marketplace.getEngine()).put("currency", "RUB");
        if (!marketplace.supportsReviews()) {
            result.put("reviews_notice", "ReefAPI не возвращает тексты отзывов для Яндекс Маркета.");
            copyText(response.path("data").path("region"), "delivery_point", result, "price_region", 100);
        }
        return result;
    }

    private String getProductTitle(ReefMarketplace marketplace, JsonNode product) {
        return product.path(marketplace == ReefMarketplace.OZON ? "name" : "title").asString("");
    }

    private ObjectNode createOffer(ReefMarketplace marketplace, JsonNode row, String id, String title) {
        var offer = objectMapper.createObjectNode()
                .put("id", id)
                .put("name", TextUtility.limitText(title, 300, TRUNCATION_MARK));
        copyProductUrl(marketplace, row, id, offer);
        if (!offer.has("url") && marketplace.getProductUrlTemplate() != null) {
            offer.put("url", marketplace.getProductUrlTemplate().formatted(id));
        }
        boolean ozon = marketplace == ReefMarketplace.OZON;
        copyPositivePrice(row, ozon ? "listed_price_rub" : "price", offer, ozon ? "listed_price" : "price");
        copyRatings(marketplace, row, offer);
        return offer;
    }

    private void copyProductUrl(ReefMarketplace marketplace, JsonNode source, String id, ObjectNode offer) {
        String url = source.path("url").asString("");
        if (marketplace.findProductId(url).filter(id::equals).isPresent()) {
            offer.put("url", url);
        }
    }

    private JsonNode requestProductDetails(ReefMarketplace marketplace, String id) throws IOException {
        Map<String, Object> params = switch (marketplace) {
            case WILDBERRIES -> Map.of("product_id", id, "country", "ru");
            case OZON -> Map.of("sku", id, "details", true);
            case YANDEX_MARKET -> Map.of("product_id", id);
        };
        return request(marketplace, marketplace.getDetailsAction(), params);
    }

    private JsonNode readProduct(JsonNode response) {
        JsonNode data = response.path("data");
        return data.path("product").isObject() ? data.path("product") : data;
    }

    private void copyProductDetails(ReefMarketplace marketplace, String id, JsonNode response, JsonNode product,
                                    ObjectNode offer) {
        boolean ozon = marketplace == ReefMarketplace.OZON;
        if (marketplace == ReefMarketplace.YANDEX_MARKET) {
            copyProductUrl(marketplace, product, id, offer);
        }
        copyPositivePrice(product, ozon ? "price_rub" : "price", offer, "price");
        if (ozon) {
            copyPositivePrice(product, "card_price_rub", offer, "card_price");
        }
        JsonNode available = product.path(ozon ? "is_available" : "available");
        if (available.isBoolean()) {
            offer.set("available", available);
        }
        copyRatings(marketplace, product, offer);
        copyText(response.path("meta"), "fetched_at", offer, "details_fetched_at", 64);
        JsonNode characteristics = product.path(ozon ? "characteristics" : "specifications");
        addCharacteristics(characteristics, offer);
    }

    private void addCharacteristics(JsonNode source, ObjectNode offer) {
        var characteristics = objectMapper.createArrayNode();
        if (source.isObject()) {
            for (var entry : source.properties()) {
                addCharacteristic(characteristics, entry.getKey(), entry.getValue());
                if (characteristics.size() == MAX_CHARACTERISTICS) {
                    break;
                }
            }
        } else if (source.isArray()) {
            for (JsonNode entry : source) {
                addCharacteristic(characteristics, entry.path("name").asString(""), entry.path("value"));
                if (characteristics.size() == MAX_CHARACTERISTICS) {
                    break;
                }
            }
        }
        if (!characteristics.isEmpty()) {
            offer.set("characteristics", characteristics);
        }
    }

    private void addCharacteristic(ArrayNode target, String name, JsonNode value) {
        if (!StringUtils.hasText(name) || value.isNull() || value.isMissingNode()) {
            return;
        }
        String description = (value.isObject() || value.isArray()) ? objectMapper.writeValueAsString(value) : value.asString("");
        if (StringUtils.hasText(description)) {
            target.addObject()
                    .put("name", TextUtility.limitText(name, 100, TRUNCATION_MARK))
                    .put("value", TextUtility.limitText(description, 180, TRUNCATION_MARK));
        }
    }

    private void loadReviews(ReefMarketplace marketplace, String id, ObjectNode offer) throws IOException {
        if (offer.has("review_count") && offer.path("review_count").asLong() == 0) {
            return;
        }
        Map<String, Object> params = marketplace == ReefMarketplace.WILDBERRIES
                ? Map.of("product_id", id, "with", "text", "limit", MAX_REVIEWS, "this_variant_only", true)
                : Map.of("sku", id, "page", 1);
        JsonNode data = request(marketplace, marketplace.getReviewsAction(), params).path("data");
        JsonNode source = data.path(marketplace == ReefMarketplace.WILDBERRIES ? "reviews" : "results");
        if (!source.isArray()) {
            throw new IOException("ReefAPI не вернул список отзывов.");
        }

        var reviews = offer.putArray("review_sample");
        for (JsonNode row : source) {
            var review = objectMapper.createObjectNode();
            for (String field : List.of("text", "pros", "cons")) {
                copyText(row, field, review, field, MAX_REVIEW_TEXT_LENGTH);
            }
            if (!review.isEmpty()) {
                copyNumber(row, "rating", review, "rating");
                reviews.add(review);
                if (reviews.size() == MAX_REVIEWS) {
                    break;
                }
            }
        }
    }

    private boolean fitsBudget(ObjectNode offer, BigDecimal maxPrice) {
        JsonNode price = offer.path("price");
        return maxPrice == null || (price.isNumber() && price.decimalValue().compareTo(maxPrice) <= 0);
    }

    private void copyRatings(ReefMarketplace marketplace, JsonNode source, ObjectNode target) {
        copyNumber(source, "rating", target, "rating");
        String countField = switch (marketplace) {
            case WILDBERRIES -> "review_count";
            case OZON -> "reviews_count";
            case YANDEX_MARKET -> "rating_count";
        };
        JsonNode count = source.path(countField);
        if (count.isIntegralNumber() && count.canConvertToLong() && count.asLong() >= 0) {
            target.set(marketplace == ReefMarketplace.YANDEX_MARKET ? "rating_count" : "review_count", count);
        }
    }

    private void copyPositivePrice(JsonNode source, String field, ObjectNode target, String targetField) {
        JsonNode value = source.path(field);
        if (value.isNumber() && value.decimalValue().signum() > 0) {
            target.set(targetField, value);
        }
    }

    private void copyNumber(JsonNode source, String field, ObjectNode target, String targetField) {
        JsonNode value = source.path(field);
        if (value.isNumber()) {
            target.set(targetField, value);
        }
    }

    private void copyText(JsonNode source, String field, ObjectNode target, String targetField, int limit) {
        JsonNode value = source.path(field);
        if (value.isString() && StringUtils.hasText(value.asString())) {
            target.put(targetField, TextUtility.limitText(value.asString().strip(), limit, TRUNCATION_MARK));
        }
    }

    private JsonNode request(ReefMarketplace marketplace, String action, Object params) throws IOException {
        if (client == null) {
            throw new IOException("ReefAPI не настроен. Укажите REEF_API_KEY в .env.");
        }

        long startedAt = System.nanoTime();
        try {
            var reply = client.post()
                    .uri("/" + marketplace.getEngine() + "/v1/" + action)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(params)
                    .retrieve()
                    .toEntity(JsonNode.class);
            if (!reply.getStatusCode().is2xxSuccessful()) {
                throw describeError(reply.getStatusCode().value(), "", marketplace, action);
            }
            JsonNode payload = reply.getBody();
            if (payload != null && payload.path("ok").asBoolean(false) && payload.path("data").isObject()) {
                return payload;
            }
            String code = payload == null ? "" : payload.path("error").path("code").asString("");
            throw describeError(reply.getStatusCode().value(), code, marketplace, action);
        } catch (RestClientResponseException failure) {
            throw describeError(failure.getStatusCode().value(), "", marketplace, action);
        } catch (ResourceAccessException failure) {
            long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
            log.warn("Сетевая ошибка ReefAPI: площадка={}, операция={}, причина={}, времяМс={}",
                    marketplace.getEngine(), action, failure.getMostSpecificCause().getClass().getSimpleName(), elapsedMillis);
            if (failure.contains(HttpTimeoutException.class) || failure.contains(SocketTimeoutException.class)) {
                throw new IOException("Запрос к ReefAPI превысил время ожидания.", failure);
            }
            throw new IOException("Сетевая ошибка при обращении к ReefAPI.", failure);
        } catch (RestClientException | HttpMessageConversionException failure) {
            log.warn("Ошибка обработки ответа ReefAPI: площадка={}, операция={}, тип={}", marketplace.getEngine(), action,
                    failure.getClass().getSimpleName());
            throw new IOException("Не удалось обработать ответ ReefAPI.", failure);
        }
    }

    private IOException describeError(int status, String code, ReefMarketplace marketplace, String action) {
        log.warn("ReefAPI не выполнил запрос: площадка={}, операция={}, HTTP {}", marketplace.getEngine(), action, status);
        if (status == 401 || status == 403 || "AUTH_FAILED".equals(code)) {
            return new IOException("ReefAPI отклонил авторизацию. Проверьте REEF_API_KEY.");
        }
        if (status == 402 || "QUOTA_EXCEEDED".equals(code)) {
            return new IOException("Закончились кредиты ReefAPI.");
        }
        if (status == 429 || "RATE_LIMITED".equals(code)) {
            return new IOException("ReefAPI ограничил частоту запросов. Повторите поиск позже.");
        }
        if (status == 404 || "NOT_FOUND".equals(code)) {
            return new IOException("ReefAPI не нашёл запрошенные данные.");
        }
        return new IOException("ReefAPI не смог получить данные с площадки.");
    }
}
