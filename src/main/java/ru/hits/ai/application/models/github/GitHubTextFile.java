package ru.hits.ai.application.models.github;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Содержимое файла GitHub и SHA его blob.
 */
@Getter
@RequiredArgsConstructor
public class GitHubTextFile {

    private final String sha;
    private final String text;
}
