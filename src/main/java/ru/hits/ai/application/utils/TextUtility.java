package ru.hits.ai.application.utils;

import lombok.experimental.UtilityClass;

@UtilityClass
public class TextUtility {

    public String limitText(String text, int maxContentLength, String suffix) {
        if (maxContentLength < 0) {
            throw new IllegalArgumentException("Лимит текста не может быть отрицательным.");
        }
        if (text == null || text.length() <= maxContentLength) {
            return text;
        }

        int end = maxContentLength;
        if (end > 0 && Character.isSurrogatePair(text.charAt(end - 1), text.charAt(end))) {
            end--;
        }
        return text.substring(0, end) + suffix;
    }
}
