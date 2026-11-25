package ru.hits.ai.application.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;
import java.util.Optional;

@Getter
@RequiredArgsConstructor
public enum AiModel {

    GPT_5_NANO(ModelFamily.GPT, "gpt-5-nano", "GPT-5 Nano", "Самая экономичная GPT в списке. Подходит для коротких и простых задач."),
    GPT_5_MINI(ModelFamily.GPT, "gpt-5-mini", "GPT-5 Mini", "Универсальная GPT для текста и кода. Мощнее и дороже Nano."),
    GPT_6_LUNA(ModelFamily.GPT, "gpt-6-luna", "GPT-6 Luna", "Быстрый и доступный GPT-6 для коротких повседневных задач."),
    GPT_62_SOL(ModelFamily.GPT, "gpt-6.2-sol", "GPT-6.2 Sol", "Баланс качества и цены для сложного кода и многошаговых задач."),
    GPT_62_ASTRA(ModelFamily.GPT, "gpt-6.2-astra", "GPT-6.2 Astra", "Флагман GPT для самых сложных задач. Стоит дороже Sol."),
    CLAUDE_HAIKU(ModelFamily.CLAUDE, "claude-haiku", "Claude Haiku 4.5", "Лёгкая модель семейства Claude для быстрых ответов."),
    CLAUDE_SONNET(ModelFamily.CLAUDE, "claude-sonnet", "Claude Sonnet 4.6", "Баланс возможностей и цены для программирования и анализа."),
    CLAUDE_OPUS(ModelFamily.CLAUDE, "claude-opus", "Claude Opus 4.7", "Старшая модель поколения Claude 4. Для сложных задач."),
    CLAUDE_HAIKU_55(ModelFamily.CLAUDE, "claude-haiku-5.5", "Claude Haiku 5.5", "Быстрый и самый доступный Claude в списке для коротких ответов и простого кода."),
    CLAUDE_SONNET_55(ModelFamily.CLAUDE, "claude-sonnet-5.5", "Claude Sonnet 5.5", "Универсальная модель для анализа и программирования. Доступнее Opus 5.5."),
    CLAUDE_OPUS_55(ModelFamily.CLAUDE, "claude-opus-5.5", "Claude Opus 5.5", "Старшая модель Opus для сложного кода и длинных многошаговых задач."),
    CLAUDE_FABLE_52(ModelFamily.CLAUDE, "claude-fable-5.2", "Claude Fable 5.2", "Премиальная модель для сложного анализа и рассуждений. Стоит дороже Opus 5.5."),
    GEMINI_FLASH(ModelFamily.GEMINI, "gemini-flash", "Gemini 3.7 Flash", "Быстрая модель для повседневных задач и работы с длинным контекстом."),
    GEMINI_PRO(ModelFamily.GEMINI, "gemini-pro", "Gemini 3.1 Pro Preview", "Для сложных рассуждений и кода. Предварительная версия."),
    GEMINI_38_FLASH(ModelFamily.GEMINI, "gemini-3.8-flash", "Gemini 3.8 Flash", "Быстрая модель для повседневных задач и длинного контекста."),
    GEMINI_4_HYDROGEN(ModelFamily.GEMINI, "gemini-4-hydrogen", "Gemini 4 Hydrogen", "Самый доступный вариант Gemini 4 в списке."),
    GEMINI_4_CARBON(ModelFamily.GEMINI, "gemini-4-carbon", "Gemini 4 Carbon", "Золотая середина Gemini 4 по цене. Для кода и многошаговых задач."),
    GEMINI_4_NEON(ModelFamily.GEMINI, "gemini-4-neon", "Gemini 4 Neon", "Самый дорогой Gemini 4 в списке. Для сложных рассуждений."),
    GROK(ModelFamily.GROK, "grok", "Grok 4.7", "Актуальная версия Grok для анализа и многошаговых задач."),
    GROK_46(ModelFamily.GROK, "grok-4.6", "Grok 4.6", "Предыдущее поколение Grok для программирования, анализа и технических задач."),
    GROK_43(ModelFamily.GROK, "grok-4.3", "Grok 4.3", "Более экономичный вариант Grok для повседневных вопросов и рассуждений."),
    QWEN_FLASH(ModelFamily.QWEN, "qwen-flash", "Qwen3.8 Flash", "Быстрая и экономичная модель общего назначения."),
    QWEN_4_MAX(ModelFamily.QWEN, "qwen-4-max", "Qwen4 Max", "Флагман Qwen для сложного кода, анализа и длинного контекста."),
    DEEPSEEK_FLASH(ModelFamily.DEEPSEEK, "deepseek", "DeepSeek V4 Flash", "Экономичная модель для обычных задач. Используется по умолчанию."),
    DEEPSEEK_41_FLASH(ModelFamily.DEEPSEEK, "deepseek-4.1-flash", "DeepSeek V4.1 Flash", "Экономичная модель для повседневных задач и работы с инструментами."),
    DEEPSEEK_41_FLASH_1017(ModelFamily.DEEPSEEK, "deepseek-4.1-flash-1017", "DeepSeek V4.1 Flash 1017", "Более свежая версия V4.1 Flash. Стоит дороже базового варианта.");

    private final ModelFamily family;
    private final String alias;
    private final String label;
    private final String description;

    public static Optional<AiModel> findByAlias(String alias) {
        return Arrays.stream(values()).filter(model -> model.getAlias().equalsIgnoreCase(alias)).findFirst();
    }
}
