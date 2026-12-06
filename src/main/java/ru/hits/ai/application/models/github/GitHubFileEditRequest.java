package ru.hits.ai.application.models.github;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Запрос на создание текстового файла или замену фрагмента.
 */
@Getter
@RequiredArgsConstructor
public class GitHubFileEditRequest {

    private final String repository;
    private final String path;
    private final String baseBranch;
    private final String oldText;
    private final String newText;
    private final String title;

    public boolean createsFile() {
        return oldText == null;
    }
}
