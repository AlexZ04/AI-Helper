package ru.hits.ai.application.models.github;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * Правка, которую пользователь может подтвердить по показанному diff.
 */
@Getter
@RequiredArgsConstructor
public class GitHubFileEdit {

    private final UUID id;
    private final GitHubFileEditRequest request;
    private final String fileSha;
    private final String updatedText;
    private final String diff;
    private final Instant expiresAt;
}
