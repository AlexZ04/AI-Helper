package ru.hits.ai.application.service.github;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.hits.ai.application.enums.AgentCommands;
import ru.hits.ai.application.enums.SessionPlatform;
import ru.hits.ai.application.models.github.GitHubFileEdit;
import ru.hits.ai.application.models.github.GitHubFileEditRequest;
import ru.hits.ai.application.models.github.GitHubTextFile;
import ru.hits.ai.client.github.GitHubApiClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Готовит diff и публикует правку в отдельной ветке по подтверждению пользователя.
 */
@Service
@RequiredArgsConstructor
public class GitHubFileEditService {

    private static final Duration EDIT_TTL = Duration.ofMinutes(15);
    private static final int MAX_FILE_BYTES = 32 * 1024;
    private static final int MAX_DIFF_LENGTH = 2800;
    private static final Pattern REPOSITORY_NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9_.-]{1,100}");
    private static final String NO_PREVIEW = "Предпросмотр недоступен. Подготовьте новый diff в этом интерфейсе.";

    private final GitHubApiClient github;
    private final Map<String, GitHubFileEdit> pendingEdits = new ConcurrentHashMap<>();

    public String prepare(SessionPlatform platform, String userId, GitHubFileEditRequest request) throws IOException {
        String owner = editOwner(platform, userId);
        validateRequest(request);
        String branch = request.getBaseBranch();
        if (branch.isBlank()) {
            branch = github.readDefaultEditBranch(request.getRepository());
        }
        var resolved = new GitHubFileEditRequest(request.getRepository(), request.getPath(), branch,
                request.getOldText(), request.getNewText(), request.getTitle());
        String head = github.readEditBranchHead(resolved.getRepository(), branch);
        GitHubFileEdit edit = resolved.createsFile() ? prepareNewFile(resolved, head) : createPreview(resolved,
                github.readTextFileForEdit(resolved.getRepository(), resolved.getPath(), head));
        Instant now = Instant.now();
        pendingEdits.entrySet().removeIf(entry -> !entry.getValue().getExpiresAt().isAfter(now));
        pendingEdits.put(owner, edit);
        return describePreview(edit);
    }

    public String confirm(SessionPlatform platform, String userId, UUID id) {
        String owner = editOwner(platform, userId);
        GitHubFileEdit edit = takePreview(owner, id);
        if (edit == null) {
            return NO_PREVIEW;
        }

        GitHubFileEditRequest request = edit.getRequest();
        String head;
        try {
            head = github.readEditBranchHead(request.getRepository(), request.getBaseBranch());
            if (request.createsFile()) {
                requireUnusedPath(request, head);
            } else {
                GitHubTextFile currentFile = github.readTextFileForEdit(request.getRepository(), request.getPath(), head);
                if (!edit.getFileSha().equals(currentFile.getSha())) {
                    return refreshPreview(owner, request, currentFile);
                }
            }
        } catch (IOException failure) {
            return "Не удалось повторно проверить файл GitHub. " + failure.getMessage();
        } catch (IllegalArgumentException failure) {
            return failure.getMessage();
        }
        return publishEdit(edit, head);
    }

    public String cancel(SessionPlatform platform, String userId, UUID id) {
        return takePreview(editOwner(platform, userId), id) == null ? NO_PREVIEW : "Предпросмотр правки GitHub отменён.";
    }

    private GitHubFileEdit takePreview(String owner, UUID id) {
        GitHubFileEdit edit = pendingEdits.get(owner);
        if (edit == null || !edit.getId().equals(id) || !pendingEdits.remove(owner, edit)) {
            return null;
        }
        return edit.getExpiresAt().isAfter(Instant.now()) ? edit : null;
    }

    private String refreshPreview(String owner, GitHubFileEditRequest request, GitHubTextFile currentFile) {
        GitHubFileEdit refreshed;
        try {
            refreshed = createPreview(request, currentFile);
        } catch (IllegalArgumentException failure) {
            return "Файл изменился после предпросмотра. " + failure.getMessage() + " Подготовьте правку заново.";
        }
        if (pendingEdits.putIfAbsent(owner, refreshed) != null) {
            return "Файл изменился, и уже есть более свежий предпросмотр. Используйте команду из нового diff.";
        }
        return "Файл изменился после предпросмотра. Проверьте новый diff и подтвердите его.\n\n"
                + describePreview(refreshed);
    }

    private String publishEdit(GitHubFileEdit edit, String head) {
        GitHubFileEditRequest request = edit.getRequest();
        String repository = request.getRepository();
        String branch = "ai-helper/edit-" + edit.getId();
        String step = "создании ветки";
        try {
            github.createEditBranch(repository, branch, head);
            step = "создании коммита";
            github.commitFileChange(repository, request.getPath(), branch, edit.getFileSha(), edit.getUpdatedText(), request.getTitle());
            step = "создании черновика PR";
            String pullRequestUrl = github.createDraftPullRequest(repository, branch, request.getBaseBranch(), request.getTitle());
            return "Создан черновик PR для " + repository + "\n" + pullRequestUrl;
        } catch (IOException failure) {
            return "GitHub не подтвердил успех при " + step + ". " + failure.getMessage()
                    + "\nПеред повторной правкой проверьте ветку " + branch + " в " + repository + ".";
        }
    }

    private GitHubFileEdit prepareNewFile(GitHubFileEditRequest request, String head) throws IOException {
        requireUnusedPath(request, head);
        return buildPreview(request, null, "", request.getNewText());
    }

    private void requireUnusedPath(GitHubFileEditRequest request, String head) throws IOException {
        if (github.pathExistsAtCommit(request.getRepository(), request.getPath(), head)) {
            throw new IllegalArgumentException("В целевой ветке уже есть файл или каталог по указанному пути.");
        }
    }

    private GitHubFileEdit createPreview(GitHubFileEditRequest request, GitHubTextFile file) {
        String original = file.getText();
        String oldText = request.getOldText();
        int start = original.indexOf(oldText);
        if (start < 0 || !oldText.isEmpty() && original.indexOf(oldText, start + 1) >= 0
                || oldText.isEmpty() && !original.isEmpty()) {
            throw new IllegalArgumentException("Для правки нужен точный уникальный исходный фрагмент.");
        }
        String updated = original.substring(0, start) + request.getNewText() + original.substring(start + oldText.length());
        if (updated.equals(original)) {
            throw new IllegalArgumentException("Замена не меняет содержимое файла.");
        }
        return buildPreview(request, file.getSha(), original, updated);
    }

    private GitHubFileEdit buildPreview(GitHubFileEditRequest request, String fileSha, String original, String updated) {
        validateText(updated);
        String diff = request.createsFile() && updated.isEmpty() ? "Будет создан пустой файл.\n" : buildDiff(original, updated);
        if (diff.length() > MAX_DIFF_LENGTH) {
            throw new IllegalArgumentException("Diff слишком большой для предпросмотра. Сократите правку.");
        }
        return new GitHubFileEdit(UUID.randomUUID(), request, fileSha, updated, diff, Instant.now().plus(EDIT_TTL));
    }

    private String describePreview(GitHubFileEdit edit) {
        GitHubFileEditRequest request = edit.getRequest();
        String command = AgentCommands.GITHUB_EDIT.getValue();
        String action = request.createsFile() ? "Создать файл" : "Изменить файл";
        return "Предпросмотр правки GitHub\n%s · %s\n%s %s\nКоммит «%s»\n\n%s\n"
                .formatted(request.getRepository(), request.getBaseBranch(), action, request.getPath(), request.getTitle(), edit.getDiff())
                + "После подтверждения агент создаст отдельную ветку, коммит и черновик PR.\n"
                + "Подтвердить  " + command + " confirm " + edit.getId() + "\n"
                + "Отменить  " + command + " cancel " + edit.getId() + "\n"
                + "Предпросмотр действует 15 минут.";
    }

    private String buildDiff(String original, String updated) {
        List<String> before = original.isEmpty() ? List.of() : List.of(original.split("(?<=\\n)"));
        List<String> after = updated.isEmpty() ? List.of() : List.of(updated.split("(?<=\\n)"));
        int prefix = 0;
        while (prefix < before.size() && prefix < after.size() && before.get(prefix).equals(after.get(prefix))) {
            prefix++;
        }
        int beforeEnd = before.size();
        int afterEnd = after.size();
        while (beforeEnd > prefix && afterEnd > prefix && before.get(beforeEnd - 1).equals(after.get(afterEnd - 1))) {
            beforeEnd--;
            afterEnd--;
        }
        int removed = beforeEnd - prefix;
        int added = afterEnd - prefix;
        var diff = new StringBuilder("@@ -%d,%d +%d,%d @@\n".formatted(
                removed == 0 ? prefix : prefix + 1, removed, added == 0 ? prefix : prefix + 1, added));
        appendDiffLines(diff, '-', before.subList(prefix, beforeEnd));
        appendDiffLines(diff, '+', after.subList(prefix, afterEnd));
        return diff.toString();
    }

    private void appendDiffLines(StringBuilder diff, char prefix, List<String> lines) {
        for (String line : lines) {
            diff.append(prefix).append(line.replace("\r", "␍"));
            if (!line.endsWith("\n")) {
                diff.append("\n\\ Нет перевода строки в конце файла\n");
            }
        }
    }

    private void validateRequest(GitHubFileEditRequest request) {
        String repository = request.getRepository();
        if (!REPOSITORY_NAME.matcher(repository).matches() || repository.endsWith("/.") || repository.endsWith("/..")) {
            throw new IllegalArgumentException("Укажите репозиторий в формате owner/name.");
        }
        String path = request.getPath();
        if (path.length() > 350 || path.indexOf('\\') >= 0 || path.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Укажите корректный относительный путь к файлу.");
        }
        for (String part : path.split("/", -1)) {
            if (part.isBlank() || ".".equals(part) || "..".equals(part)) {
                throw new IllegalArgumentException("Укажите корректный относительный путь к файлу.");
            }
        }
        if (path.toLowerCase(Locale.ROOT).startsWith(".github/workflows/")) {
            throw new IllegalArgumentException("Правки GitHub Actions через этот инструмент недоступны.");
        }
        if (request.getBaseBranch().length() > 255 || request.getBaseBranch().chars().anyMatch(Character::isISOControl)
                || request.getTitle().isBlank() || request.getTitle().length() > 120
                || request.getTitle().chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Укажите корректную ветку и заголовок правки до 120 символов.");
        }
        if (!request.createsFile()) {
            validateText(request.getOldText());
        }
        validateText(request.getNewText());
    }

    private void validateText(String text) {
        if (text.getBytes(StandardCharsets.UTF_8).length > MAX_FILE_BYTES
                || text.chars().anyMatch(ch -> Character.isISOControl(ch) && ch != '\t' && ch != '\r' && ch != '\n')) {
            throw new IllegalArgumentException("Для правки требуется обычный текст UTF-8 не больше 32 КиБ.");
        }
    }

    private String editOwner(SessionPlatform platform, String userId) {
        if (platform == null || userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("Для правки GitHub требуется авторизованный пользователь.");
        }
        return platform.name() + ":" + userId;
    }
}
