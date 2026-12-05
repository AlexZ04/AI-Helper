package ru.hits.ai.client.cli.terminal;

import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Преобразует Markdown ответа в формат, читаемый в терминале.
 */
@UtilityClass
public class CliMarkdownRenderer {

    private static final String ANSI_BOLD = "\u001b[1m";
    private static final String ANSI_BOLD_ITALIC = "\u001b[1;3m";
    private static final String ANSI_ITALIC = "\u001b[3m";
    private static final String ANSI_STRIKE = "\u001b[9m";
    private static final String ANSI_CODE = "\u001b[96m";
    private static final String ANSI_DIM = "\u001b[90m";
    private static final String ANSI_RESET = "\u001b[0m";
    private static final String ANSI_RESET_BOLD = "\u001b[22m";
    private static final String ANSI_RESET_ITALIC = "\u001b[23m";
    private static final String ANSI_RESET_STRIKE = "\u001b[29m";
    private static final String ANSI_RESET_CODE = "\u001b[39m";
    private static final String PLACEHOLDER = "\u0000%d\u0000";

    private static final Pattern CODE_SPAN = Pattern.compile("(`+)(.+?)\\1");
    private static final Pattern IMAGE = Pattern.compile("!\\[([^\\]]*)]\\(\\s*(\\S+?)\\s*(?:\"[^\"]*\")?\\)");
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]+)]\\(\\s*(\\S+?)\\s*(?:\"[^\"]*\")?\\)");
    private static final Pattern STRONG_ITALIC = Pattern.compile("(\\*\\*\\*|___)(.+?)\\1");
    private static final Pattern STRONG = Pattern.compile("(\\*\\*|__)(.+?)\\1");
    private static final Pattern EMPHASIS = Pattern.compile(
            "(?<![\\w*])\\*(?![\\s*])([^*]+?)(?<!\\s)\\*(?![\\w*])|(?<![\\w_])_(?![\\s_])([^_]+?)(?<!\\s)_(?![\\w_])");
    private static final Pattern STRIKE = Pattern.compile("~~(.+?)~~");
    private static final Pattern ESCAPE = Pattern.compile("\\\\([\\\\`*_{}\\[\\]()#+\\-.!_>~|])");
    private static final Pattern FENCE = Pattern.compile("^\\s*(`{3,}|~{3,})(.*)$");
    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s+(.*)$");
    private static final Pattern RULE = Pattern.compile("^\\s*([-*_])(?:[ \\t]*\\1){2,}[ \\t]*$");

    public String render(String markdown, boolean ansi) {
        if (markdown == null || markdown.isBlank()) {
            return "";
        }

        StringBuilder result = new StringBuilder();
        String fence = null;
        for (String line : markdown.replace("\r\n", "\n").split("\n", -1)) {
            Matcher opening = FENCE.matcher(line);
            if (fence == null && opening.matches()) {
                fence = opening.group(1);
                result.append(dim(line, ansi)).append('\n');
            } else if (fence != null) {
                if (closesFence(line, fence)) {
                    fence = null;
                    result.append(dim(line, ansi)).append('\n');
                } else {
                    result.append(line).append('\n');
                }
            } else {
                result.append(formatLine(line, ansi)).append('\n');
            }
        }
        return result.toString().stripTrailing() + "\n";
    }

    private boolean closesFence(String line, String fence) {
        String stripped = line.strip();
        return stripped.length() >= fence.length()
                && stripped.chars().allMatch(character -> character == fence.charAt(0));
    }

    private String formatLine(String line, boolean ansi) {
        Matcher heading = HEADING.matcher(line);
        if (heading.matches()) {
            return wrap(formatInline(heading.group(2), ansi), ANSI_BOLD, ANSI_RESET_BOLD, ansi);
        }
        return RULE.matcher(line).matches() ? dim(line, ansi) : formatInline(line, ansi);
    }

    private String formatInline(String text, boolean ansi) {
        List<String> codeSpans = new ArrayList<>();
        Matcher code = CODE_SPAN.matcher(text);
        StringBuilder protectedText = new StringBuilder();
        while (code.find()) {
            code.appendReplacement(protectedText, Matcher.quoteReplacement(PLACEHOLDER.formatted(codeSpans.size())));
            codeSpans.add(code.group(2));
        }
        code.appendTail(protectedText);
        String result = protectedText.toString();

        result = replaceAll(IMAGE, result, match -> link(match.group(1).isBlank() ? match.group(2) : match.group(1),
                match.group(2), ansi));
        result = replaceAll(LINK, result, match -> link(match.group(1), match.group(2), ansi));
        result = replaceAll(STRONG_ITALIC, result, match -> wrap(match.group(2), ANSI_BOLD_ITALIC, ANSI_RESET, ansi));
        result = replaceAll(STRONG, result, match -> wrap(match.group(2), ANSI_BOLD, ANSI_RESET_BOLD, ansi));
        result = replaceAll(EMPHASIS, result, match -> wrap(match.group(1) != null ? match.group(1) : match.group(2),
                ANSI_ITALIC, ANSI_RESET_ITALIC, ansi));
        result = replaceAll(STRIKE, result, match -> wrap(match.group(1), ANSI_STRIKE, ANSI_RESET_STRIKE, ansi));
        result = replaceAll(ESCAPE, result, match -> match.group(1));

        for (int index = 0; index < codeSpans.size(); index++) {
            result = result.replace(PLACEHOLDER.formatted(index), wrap(codeSpans.get(index), ANSI_CODE, ANSI_RESET_CODE, ansi));
        }
        return result;
    }

    private String link(String text, String url, boolean ansi) {
        if (text.isBlank()) {
            return url;
        }
        if (text.contains(url)) {
            return text;
        }
        return ansi ? text + " " + ANSI_DIM + "(" + url + ")" + ANSI_RESET : text + " (" + url + ")";
    }

    private String replaceAll(Pattern pattern, String text, Function<Matcher, String> replacement) {
        Matcher matcher = pattern.matcher(text);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement.apply(matcher)));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private String wrap(String text, String style, String reset, boolean ansi) {
        return ansi ? style + text + reset : text;
    }

    private String dim(String text, boolean ansi) {
        return wrap(text.stripTrailing(), ANSI_DIM, ANSI_RESET, ansi);
    }
}
