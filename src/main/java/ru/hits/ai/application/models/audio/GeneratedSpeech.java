package ru.hits.ai.application.models.audio;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class GeneratedSpeech {

    private final byte[] data;
    private final String text;
}
