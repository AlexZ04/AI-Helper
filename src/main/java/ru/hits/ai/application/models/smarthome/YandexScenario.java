package ru.hits.ai.application.models.smarthome;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class YandexScenario {

    private final String id;
    private final String name;
    private final boolean active;
}
