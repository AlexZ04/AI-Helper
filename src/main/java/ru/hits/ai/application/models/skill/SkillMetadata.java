package ru.hits.ai.application.models.skill;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class SkillMetadata {

    private final String name;
    private final String description;
}
