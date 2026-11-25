package ru.hits.ai.application.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ModelFamily {

    GPT("gpt", "GPT"),
    CLAUDE("claude", "Claude"),
    GEMINI("gemini", "Gemini"),
    GROK("grok", "Grok"),
    QWEN("qwen", "Qwen"),
    DEEPSEEK("deepseek", "DeepSeek");

    private final String key;
    private final String label;
}
