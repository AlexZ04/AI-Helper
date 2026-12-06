package ru.hits.ai.client.github;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import ru.hits.ai.application.models.github.GitHubTextFile;
import ru.hits.ai.application.utils.TextUtility;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Читает данные репозиториев и публикует подтверждённые правки через API GitHub.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GitHubApiClient {

    private static final int MAX_DESCRIPTION_LENGTH = 160;
    private static final int MAX_TITLE_LENGTH = 160;
    private static final int MAX_ISSUE_BODY_LENGTH = 600;
    private static final int MAX_COMMENT_BODY_LENGTH = 350;
    private static final int MAX_COMMIT_MESSAGE_LENGTH = 120;
    private static final int MAX_NAME_LENGTH = 120;
    private static final int MAX_FILE_BYTES = 32 * 1024;
    private static final int MAX_COMMENTS = 10;
    private static final String TRUNCATION_MARK = "…";
    private static final Pattern OBJECT_SHA = Pattern.compile("[0-9a-f]{40}");
    private static final Pattern NAME_SEGMENT = Pattern.compile("[A-Za-z0-9_.-]{1,100}");

    private final ObjectMapper objectMapper;

    @Value("${ai-helper.github.base-url}")
    private String baseUrl;

    @Value("${ai-helper.github.token}")
    private String token;

    @Value("${ai-helper.github.read-timeout-seconds}")
    private long readTimeoutSeconds;

    private volatile RestClient client;
    private volatile String ownerLogin;

    @PostConstruct
    void initialize() {
        if (StringUtils.hasText(token)) {
            client = buildClient(token.strip());
        }
    }

    public boolean isConfigured() {
        return client != null;
    }

    public synchronized void applyToken(String newToken) {
        token = newToken;
        client = buildClient(newToken);
        ownerLogin = null;
    }

    private RestClient buildClient(String value) {
        var httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        var factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(readTimeoutSeconds));
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .defaultHeader("Authorization", "Bearer " + value)
                .defaultHeader("Accept", "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .build();
    }

    public ObjectNode listRepositories(String owner, int limit) throws IOException {
        JsonNode rows;
        if (owner == null) {
            rows = request("/user/repos?sort=pushed&per_page=" + limit);
        } else {
            if (!NAME_SEGMENT.matcher(owner).matches()) {
                throw new IOException("Некорректное имя владельца: " + owner);
            }
            rows = request("/users/" + owner + "/repos?sort=pushed&per_page=" + limit);
        }
        if (!rows.isArray()) {
            throw new IOException("GitHub не вернул список репозиториев.");
        }

        var result = objectMapper.createObjectNode();
        result.put("owner", owner == null ? currentOwner() : owner);
        var repositories = result.putArray("repositories");
        for (JsonNode row : rows) {
            var item = objectMapper.createObjectNode();
            copyText(row, "full_name", item, "full_name", 140);
            if (row.path("private").asBoolean(false)) {
                item.put("private", true);
            }
            copyText(row, "description", item, "description", MAX_DESCRIPTION_LENGTH);
            copyText(row, "language", item, "language", 40);
            copyNumber(row, "stargazers_count", item, "stars");
            copyNumber(row, "open_issues_count", item, "open_issues");
            copyText(row, "pushed_at", item, "pushed_at", 40);
            copyText(row, "html_url", item, "url", 200);
            if (!item.isEmpty()) {
                repositories.add(item);
            }
        }
        return result;
    }

    public ObjectNode listIssues(String repository, String state, int limit) throws IOException {
        JsonNode rows = request("/repos/" + repository + "/issues?state=" + state
                + "&per_page=" + Math.min(limit * 2, 100));
        if (!rows.isArray()) {
            throw new IOException("GitHub не вернул список issues.");
        }

        var result = objectMapper.createObjectNode();
        result.put("repository", repository).put("state", state);
        var issues = result.putArray("issues");
        for (JsonNode row : rows) {
            if (row.has("pull_request") || issues.size() >= limit) {
                continue;
            }
            var item = objectMapper.createObjectNode();
            copyNumber(row, "number", item, "number");
            copyText(row, "title", item, "title", MAX_TITLE_LENGTH);
            copyText(row, "state", item, "state", 16);
            copyText(row.path("user"), "login", item, "author", 80);
            copyNumber(row, "comments", item, "comments");
            copyText(row, "created_at", item, "created_at", 40);
            copyText(row, "updated_at", item, "updated_at", 40);
            copyText(row, "html_url", item, "url", 200);
            if (!item.isEmpty()) {
                issues.add(item);
            }
        }
        return result;
    }

    public ObjectNode getIssue(String repository, int number) throws IOException {
        JsonNode issue = request("/repos/" + repository + "/issues/" + number);
        if (!issue.isObject() || !issue.path("number").isNumber()) {
            throw new IOException("GitHub не вернул данные issue.");
        }

        var result = objectMapper.createObjectNode();
        result.put("repository", repository).put("number", number);
        copyText(issue, "title", result, "title", MAX_TITLE_LENGTH);
        copyText(issue, "state", result, "state", 16);
        copyText(issue, "state_reason", result, "state_reason", 32);
        copyText(issue.path("user"), "login", result, "author", 80);
        copyText(issue, "created_at", result, "created_at", 40);
        copyText(issue, "updated_at", result, "updated_at", 40);
        copyText(issue, "body", result, "body", MAX_ISSUE_BODY_LENGTH);
        copyText(issue, "html_url", result, "url", 200);
        copyNumber(issue, "comments", result, "comments_total");
        if (issue.has("pull_request")) {
            result.put("pull_request", true);
        }

        JsonNode labels = issue.path("labels");
        if (labels.isArray() && !labels.isEmpty()) {
            ArrayNode names = result.putArray("labels");
            labels.forEach(label -> {
                String name = label.path("name").asString("");
                if (StringUtils.hasText(name)) {
                    names.add(TextUtility.limitText(name.strip(), 60, TRUNCATION_MARK));
                }
            });
        }

        ArrayNode comments = result.putArray("comments");
        if (!issue.has("pull_request")) {
            JsonNode list = request("/repos/" + repository + "/issues/" + number
                    + "/comments?per_page=" + MAX_COMMENTS);
            if (list.isArray()) {
                for (JsonNode row : list) {
                    var comment = objectMapper.createObjectNode();
                    copyText(row.path("user"), "login", comment, "author", 80);
                    copyText(row, "created_at", comment, "created_at", 40);
                    copyText(row, "body", comment, "body", MAX_COMMENT_BODY_LENGTH);
                    if (!comment.isEmpty()) {
                        comments.add(comment);
                    }
                }
            }
        }
        return result;
    }

    public ObjectNode listPullRequests(String repository, String state, int limit) throws IOException {
        JsonNode rows = request("/repos/" + repository + "/pulls?state=" + state + "&per_page=" + limit);
        if (!rows.isArray()) {
            throw new IOException("GitHub не вернул список pull request'ов.");
        }

        var result = objectMapper.createObjectNode();
        result.put("repository", repository).put("state", state);
        var pullRequests = result.putArray("pull_requests");
        for (JsonNode row : rows) {
            var item = objectMapper.createObjectNode();
            copyNumber(row, "number", item, "number");
            copyText(row, "title", item, "title", MAX_TITLE_LENGTH);
            copyText(row, "state", item, "state", 16);
            if (row.path("draft").asBoolean(false)) {
                item.put("draft", true);
            }
            copyText(row.path("user"), "login", item, "author", 80);
            String branch = row.path("head").path("ref").asString("") + " → " + row.path("base").path("ref").asString("");
            if (StringUtils.hasText(branch) && !" → ".equals(branch)) {
                item.put("branch", TextUtility.limitText(branch, 120, TRUNCATION_MARK));
            }
            copyText(row, "created_at", item, "created_at", 40);
            copyText(row, "updated_at", item, "updated_at", 40);
            copyText(row, "html_url", item, "url", 200);
            if (!item.isEmpty()) {
                pullRequests.add(item);
            }
        }
        return result;
    }

    public ObjectNode listCommits(String repository, String branch, int limit) throws IOException {
        StringBuilder path = new StringBuilder("/repos/").append(repository).append("/commits?per_page=").append(limit);
        if (StringUtils.hasText(branch)) {
            path.append("&sha=").append(encode(branch));
        }
        JsonNode rows = request(path.toString());
        if (!rows.isArray()) {
            throw new IOException("GitHub не вернул список коммитов.");
        }

        var result = objectMapper.createObjectNode();
        result.put("repository", repository);
        if (StringUtils.hasText(branch)) {
            result.put("branch", branch);
        }
        var commits = result.putArray("commits");
        for (JsonNode row : rows) {
            var item = objectMapper.createObjectNode();
            String sha = row.path("sha").asString("");
            if (sha.length() >= 10) {
                item.put("sha", sha.substring(0, 10));
            }
            copyText(row.path("commit").path("author"), "date", item, "date", 40);
            copyText(row.path("commit").path("author"), "name", item, "author", 80);
            String message = row.path("commit").path("message").asString("").split("\\R", 2)[0].strip();
            if (StringUtils.hasText(message)) {
                item.put("message", TextUtility.limitText(message, MAX_COMMIT_MESSAGE_LENGTH, TRUNCATION_MARK));
            }
            copyText(row, "html_url", item, "url", 200);
            if (!item.isEmpty()) {
                commits.add(item);
            }
        }
        return result;
    }

    public ObjectNode readContents(String repository, String path, String ref) throws IOException {
        String cleaned = path == null ? "" : path.strip().replaceFirst("^/+", "").replaceFirst("/+$", "");
        StringBuilder uri = new StringBuilder("/repos/").append(repository).append("/contents");
        if (!cleaned.isEmpty()) {
            uri.append('/').append(encodePath(cleaned));
        }
        if (StringUtils.hasText(ref)) {
            uri.append("?ref=").append(encode(ref));
        }
        JsonNode node = request(uri.toString());

        var result = objectMapper.createObjectNode();
        result.put("repository", repository).put("path", cleaned.isEmpty() ? "/" : cleaned);
        if (StringUtils.hasText(ref)) {
            result.put("ref", ref);
        }
        if (node.isArray()) {
            result.put("type", "directory");
            var entries = result.putArray("entries");
            for (JsonNode row : node) {
                var entry = objectMapper.createObjectNode();
                copyText(row, "name", entry, "name", MAX_NAME_LENGTH);
                copyText(row, "type", entry, "type", 20);
                copyNumber(row, "size", entry, "size");
                if (!entry.isEmpty()) {
                    entries.add(entry);
                }
            }
            return result;
        }
        if (!node.isObject()) {
            throw new IOException("GitHub не вернул содержимое репозитория.");
        }

        String type = node.path("type").asString("");
        result.put("type", StringUtils.hasText(type) ? type : "file");
        copyNumber(node, "size", result, "size");
        if (!"file".equals(type)) {
            copyText(node, "html_url", result, "url", 200);
            return result;
        }

        String content = node.path("content").asString("");
        if (!"base64".equals(node.path("encoding").asString("")) || !StringUtils.hasText(content)) {
            result.put("note", "Файл доступен только по ссылке.");
            copyText(node, "html_url", result, "url", 200);
            return result;
        }
        long size = node.path("size").asLong(content.length());
        if (size > MAX_FILE_BYTES) {
            result.put("truncated", true).put("note", "Файл больше 32 КиБ. Запросите фрагмент через web_fetch или локальную копию.");
            copyText(node, "html_url", result, "url", 200);
            return result;
        }
        try {
            result.put("content", new String(Base64.getMimeDecoder().decode(content), StandardCharsets.UTF_8));
        } catch (IllegalArgumentException failure) {
            throw new IOException("GitHub вернул файл в неожиданном формате.");
        }
        return result;
    }

    public String readDefaultEditBranch(String repository) throws IOException {
        return requireText(editRequest(HttpMethod.GET, repository, null, null), "default_branch");
    }

    public String readEditBranchHead(String repository, String branch) throws IOException {
        JsonNode response = editRequest(HttpMethod.GET, repository, null, null, "branches", branch);
        return requireSha(response.path("commit"), "sha");
    }

    public boolean pathExistsAtCommit(String repository, String path, String commitSha) throws IOException {
        return !editRequest(HttpMethod.GET, repository, commitSha, null, true, ("contents/" + path).split("/"))
                .isMissingNode();
    }

    public GitHubTextFile readTextFileForEdit(String repository, String path, String commitSha) throws IOException {
        String[] segments = ("contents/" + path).split("/");
        JsonNode file = editRequest(HttpMethod.GET, repository, commitSha, null, segments);
        if (!"file".equals(file.path("type").asString("")) || !"base64".equals(file.path("encoding").asString(""))
                || file.hasNonNull("target") || file.hasNonNull("submodule_git_url")
                || !file.path("content").isString() || file.path("size").asLong(-1) < 0
                || file.path("size").asLong(-1) > MAX_FILE_BYTES) {
            throw new IOException("Можно редактировать только обычный текстовый файл не больше 32 КиБ.");
        }
        try {
            byte[] data = Base64.getDecoder().decode(file.path("content").asString().replace("\n", "").replace("\r", ""));
            if (data.length > MAX_FILE_BYTES) {
                throw new IOException("Файл больше 32 КиБ.");
            }
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
            if (text.indexOf('\0') >= 0) {
                throw new IOException("Файл содержит двоичные данные.");
            }
            return new GitHubTextFile(requireSha(file, "sha"), text);
        } catch (IllegalArgumentException | java.nio.charset.CharacterCodingException failure) {
            throw new IOException("GitHub вернул файл в неожиданном формате. Требуется текст UTF-8.");
        }
    }

    public void createEditBranch(String repository, String branch, String commitSha) throws IOException {
        var body = objectMapper.createObjectNode().put("ref", "refs/heads/" + branch).put("sha", commitSha);
        editRequest(HttpMethod.POST, repository, null, body, "git", "refs");
    }

    public String commitFileChange(String repository, String path, String branch, String fileSha,
                                   String content, String title) throws IOException {
        String encoded = Base64.getEncoder().encodeToString(content.getBytes(StandardCharsets.UTF_8));
        var body = objectMapper.createObjectNode().put("message", title).put("content", encoded)
                .put("branch", branch);
        if (fileSha != null) {
            body.put("sha", fileSha);
        }
        JsonNode response = editRequest(HttpMethod.PUT, repository, null, body, ("contents/" + path).split("/"));
        return requireSha(response.path("commit"), "sha");
    }

    public String createDraftPullRequest(String repository, String branch, String baseBranch, String title) throws IOException {
        var body = objectMapper.createObjectNode().put("title", title).put("head", branch)
                .put("base", baseBranch).put("draft", true);
        return requireText(editRequest(HttpMethod.POST, repository, null, body, "pulls"), "html_url");
    }

    private JsonNode editRequest(HttpMethod method, String repository, String ref, ObjectNode body, String... endpoint)
            throws IOException {
        return editRequest(method, repository, ref, body, false, endpoint);
    }

    private JsonNode editRequest(HttpMethod method, String repository, String ref, ObjectNode body,
                                 boolean allowMissingPath, String... endpoint) throws IOException {
        RestClient github = requireClient();
        try {
            var request = github.method(method).uri(builder -> {
                var uri = builder.pathSegment("repos").pathSegment(repository.split("/")).pathSegment(endpoint);
                return ref == null ? uri.build() : uri.queryParam("ref", "{ref}").build(ref);
            }).accept(MediaType.APPLICATION_JSON);
            if (body != null) {
                request.contentType(MediaType.APPLICATION_JSON).body(body);
            }
            var response = request.retrieve().toEntity(JsonNode.class);
            if (!response.getStatusCode().is2xxSuccessful()) {
                throw editError(response.getStatusCode().value());
            }
            JsonNode payload = response.getBody();
            if (payload == null || payload.isNull()) {
                throw new IOException("GitHub вернул пустой ответ.");
            }
            return payload;
        } catch (RestClientResponseException failure) {
            if (allowMissingPath && failure.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)) {
                return objectMapper.missingNode();
            }
            throw editError(failure.getStatusCode().value());
        } catch (RestClientException | HttpMessageConversionException failure) {
            log.warn("Ошибка GitHub при редактировании файла: метод={}, тип={}", method, failure.getClass().getSimpleName());
            throw new IOException("Не удалось получить ответ от GitHub.");
        }
    }

    private IOException editError(int status) {
        return switch (status) {
            case 401, 403 -> new IOException("GitHub отклонил запрос. Проверьте права GITHUB_TOKEN для репозитория.");
            case 404 -> new IOException("GitHub не нашёл репозиторий, ветку или файл либо токен не имеет доступа.");
            case 409 -> new IOException("GitHub сообщил о конфликте. Подготовьте новый diff.");
            case 422 -> new IOException("GitHub отклонил параметры запроса.");
            default -> new IOException("GitHub вернул HTTP " + status + ".");
        };
    }

    private String requireText(JsonNode response, String field) throws IOException {
        String value = response.path(field).asString("");
        if (!StringUtils.hasText(value)) {
            throw new IOException("В ответе GitHub отсутствует поле " + field + ".");
        }
        return value;
    }

    private String requireSha(JsonNode response, String field) throws IOException {
        String sha = requireText(response, field);
        if (!OBJECT_SHA.matcher(sha).matches()) {
            throw new IOException("GitHub вернул неверный SHA.");
        }
        return sha;
    }

    public String resolveRepository(String repository) throws IOException {
        String value = repository == null ? "" : repository.strip();
        if (value.isEmpty()) {
            throw new IOException("Укажите репозиторий в формате owner/name.");
        }
        int slash = value.indexOf('/');
        String owner = slash < 0 ? currentOwner() : value.substring(0, slash);
        String name = slash < 0 ? value : value.substring(slash + 1);
        if (slash >= 0 && (!NAME_SEGMENT.matcher(owner).matches() || !NAME_SEGMENT.matcher(name).matches())) {
            throw new IOException("Некорректное имя репозитория: " + value);
        }
        return owner + "/" + name;
    }

    private String currentOwner() throws IOException {
        String login = ownerLogin;
        if (login == null) {
            JsonNode user = request("/user");
            login = user.path("login").asString("");
            if (!StringUtils.hasText(login)) {
                throw new IOException("GitHub не вернул данные пользователя. Проверьте GITHUB_TOKEN.");
            }
            ownerLogin = login;
        }
        return login;
    }

    private RestClient requireClient() throws IOException {
        RestClient github = client;
        if (github == null) {
            throw new IOException("GitHub не настроен. Укажите GITHUB_TOKEN в .env.");
        }
        return github;
    }

    private JsonNode request(String path) throws IOException {
        RestClient github = requireClient();
        long startedAt = System.nanoTime();
        try {
            var reply = github.get()
                    .uri(path)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .toEntity(JsonNode.class);
            if (!reply.getStatusCode().is2xxSuccessful()) {
                throw describeError(reply.getStatusCode().value(), "");
            }
            JsonNode payload = reply.getBody();
            if (payload == null || payload.isNull() || payload.isMissingNode()) {
                throw new IOException("GitHub вернул пустой ответ.");
            }
            return payload;
        } catch (RestClientResponseException failure) {
            throw describeError(failure.getStatusCode().value(), apiMessage(failure));
        } catch (ResourceAccessException failure) {
            long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
            log.warn("Сетевая ошибка GitHub: путь={}, причина={}, времяМс={}",
                    path, failure.getMostSpecificCause().getClass().getSimpleName(), elapsedMillis);
            if (failure.contains(HttpTimeoutException.class) || failure.contains(SocketTimeoutException.class)) {
                throw new IOException("Запрос к GitHub превысил время ожидания.", failure);
            }
            throw new IOException("Сетевая ошибка при обращении к GitHub.", failure);
        } catch (RestClientException | HttpMessageConversionException failure) {
            log.warn("Ошибка обработки ответа GitHub: путь={}, тип={}", path, failure.getClass().getSimpleName());
            throw new IOException("Не удалось обработать ответ GitHub.", failure);
        }
    }

    private IOException describeError(int status, String apiMessage) {
        log.warn("GitHub не выполнил запрос: HTTP {}, сообщение={}", status, apiMessage);
        if (status == 401) {
            return new IOException("GitHub отклонил токен. Проверьте GITHUB_TOKEN.");
        }
        if (status == 403) {
            return new IOException("GitHub ограничил запрос: исчерпан лимит или у токена нет прав на ресурс.");
        }
        if (status == 404) {
            return new IOException("GitHub не нашёл ресурс. Проверьте имя репозитория и доступ токена.");
        }
        if (status == 422) {
            return new IOException("GitHub отклонил параметры запроса.");
        }
        return new IOException("GitHub не смог выполнить запрос.");
    }

    private String apiMessage(RestClientResponseException failure) {
        try {
            String message = objectMapper.readTree(failure.getResponseBodyAsString()).path("message").asString("");
            return TextUtility.limitText(message.strip(), 120, TRUNCATION_MARK);
        } catch (RuntimeException invalidBody) {
            return "";
        }
    }

    private void copyText(JsonNode source, String field, ObjectNode target, String targetField, int limit) {
        JsonNode value = source.path(field);
        if (value.isString() && StringUtils.hasText(value.asString())) {
            target.put(targetField, TextUtility.limitText(value.asString().strip(), limit, TRUNCATION_MARK));
        }
    }

    private void copyNumber(JsonNode source, String field, ObjectNode target, String targetField) {
        JsonNode value = source.path(field);
        if (value.isNumber()) {
            target.set(targetField, value);
        }
    }

    private String encodePath(String path) {
        var encoded = new StringBuilder();
        for (String segment : path.split("/")) {
            if (segment.isEmpty()) {
                continue;
            }
            if (!encoded.isEmpty()) {
                encoded.append('/');
            }
            encoded.append(encode(segment));
        }
        return encoded.toString();
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
