package ru.hits.ai.application.utils;

import lombok.experimental.UtilityClass;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.litellm.ChatToolCall;
import ru.hits.ai.application.models.tool.ToolExecutionContext;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Проверяет, содержит ли итоговая подборка товаров обязательные сведения для проверки.
 */
@UtilityClass
public class MarketplaceAnswerFormat {

    private static final Pattern OFFER_HEADING = Pattern.compile("(?m)^### +[0-9]+\\. +");
    private static final Pattern SECTION_HEADING = Pattern.compile("(?m)^## +");
    private static final Pattern LINK_FIELD = Pattern.compile("(?m)^- \\*\\*Ссылка:\\*\\* +(.+)$");
    private static final Pattern REVIEW_FIELD = Pattern.compile("(?m)^- \\*\\*Что пишут в отзывах:\\*\\* +\\S.*$");
    private static final Pattern WEB_URL = Pattern.compile("https?://[^\\s)>]+");
    private static final Pattern TABLE_DIVIDER = Pattern.compile("\\|(?:\\h*:?-{3,}:?\\h*\\|)+");

    private static final String MARKETPLACE_SHOPPING_SKILL = "marketplace-shopping";
    private static final Set<String> SHOPPING_SEARCH_TOOLS = Set.of(
            "marketplace_api_search", "marketplace_product_details", "web_search", "web_fetch");
    private static final String NO_VERIFIED_OFFERS = "Подтверждённых предложений нет.";
    private static final String COMPARISON_HEADING = "## Сравнение предложений";

    public boolean appliesTo(ToolExecutionContext context, List<ChatMessageRequest> messages) {
        return context.getActiveSkills().containsKey(MARKETPLACE_SHOPPING_SKILL)
                && messages.stream().filter(message -> message.getToolCalls() != null)
                .flatMap(message -> message.getToolCalls().stream())
                .map(ChatToolCall::getFunction)
                .anyMatch(function -> function != null && function.getName() != null
                        && SHOPPING_SEARCH_TOOLS.contains(function.getName()));
    }

    public boolean isComplete(String answer) {
        String[] offers = OFFER_HEADING.split(answer);
        if (offers.length == 1) {
            return answer.lines().anyMatch(line -> NO_VERIFIED_OFFERS.equals(line.strip()));
        }

        int offerCount = offers.length - 1;
        boolean allOffersComplete = Arrays.stream(offers).skip(1)
                .map(offer -> SECTION_HEADING.split(offer, 2)[0])
                .allMatch(MarketplaceAnswerFormat::hasRequiredFields);
        return allOffersComplete && (offerCount == 1 || hasComparisonTable(answer, offerCount));
    }

    private boolean hasRequiredFields(String offer) {
        var link = LINK_FIELD.matcher(offer);
        if (!link.find()) {
            return false;
        }
        String linkText = link.group(1);
        return (WEB_URL.matcher(linkText).find() || linkText.toLowerCase(Locale.ROOT).contains("карточку подтвердить не удалось"))
                && REVIEW_FIELD.matcher(offer).find();
    }

    private boolean hasComparisonTable(String answer, int offerCount) {
        int heading = answer.lastIndexOf("\n" + COMPARISON_HEADING);
        if (heading < 0) {
            return false;
        }
        var lines = answer.substring(heading + 1).lines().skip(1).map(String::strip)
                .filter(line -> !line.isEmpty()).toList();
        return lines.size() >= offerCount + 2 && TABLE_DIVIDER.matcher(lines.get(1)).matches()
                && lines.stream().allMatch(line -> line.startsWith("|") && line.endsWith("|"));
    }
}
