package ru.hits.ai.application.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Задаёт особенности API и форматов ссылок каждой площадки ReefAPI.
 */
@Getter
@RequiredArgsConstructor
public enum ReefMarketplace {
    WILDBERRIES("wildberries", "на Wildberries", "product/detail", "product/reviews", "product_id",
            "https://www.wildberries.ru/catalog/%s/detail.aspx",
            Pattern.compile("https://(?:www\\.)?wildberries\\.ru/catalog/([1-9][0-9]{0,18})/detail\\.aspx")),
    OZON("ozon", "на Ozon", "product", "reviews", "sku", "https://www.ozon.ru/product/%s/",
            Pattern.compile("https://(?:www\\.)?ozon\\.ru/product/(?:[a-zA-Z0-9%_-]+-)?([1-9][0-9]{0,18})/?")),
    YANDEX_MARKET("yandex-market", "на Яндекс Маркете", "product/detail", null, "product_id", null,
            Pattern.compile("https://market\\.yandex\\.ru/card/[^/?#\\s]+/([1-9][0-9]{0,18})/?"));

    private final String engine;
    private final String searchLocation;
    private final String detailsAction;
    private final String reviewsAction;
    private final String productIdField;
    private final String productUrlTemplate;
    private final Pattern productUrlPattern;

    public Optional<String> findProductId(String canonicalUrl) {
        var match = productUrlPattern.matcher(canonicalUrl);
        return match.matches() ? Optional.of(match.group(1)) : Optional.empty();
    }

    public boolean supportsReviews() {
        return reviewsAction != null;
    }

    public static Optional<ReefMarketplace> findByEngine(String engine) {
        return Arrays.stream(values()).filter(marketplace -> marketplace.engine.equals(engine)).findFirst();
    }
}
