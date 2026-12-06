package ru.hits.ai.client.litellm;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import ru.hits.ai.application.models.litellm.*;
import ru.hits.ai.infrastructure.observability.GatewayTelemetryInterceptor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Map;
import java.util.Base64;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;

/**
 * Отправляет запросы моделей и подсчёта токенов через LiteLLM Proxy.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LiteLlmClient {

    private final GatewayTelemetryInterceptor telemetryInterceptor;
    private final ObjectMapper objectMapper;

    private static final String NO_TOOL_CALLS = "none";
    private static final Pattern RESPONSE_PLANNING = Pattern.compile(
            "(?imu)^\\h*(?:(?:теперь\\h+)?respond:\\h*(?:user|the\\h+user)\\b"
                    + "|user\\h+asks\\h+next\\?|what\\h+is\\h+the\\h+current\\h+user\\h+instruction\\?)");
    private static final Pattern RAW_LLM_TOOL_CALL = Pattern.compile(
            "^\\s*<｜DSML｜\\s*(?:tool_calls|calls|invoke)(?=\\s|>|$)");

    @Value("${ai-helper.litellm.api-key}")
    private String apiKey;

    @Value("${ai-helper.litellm.base-url}")
    private String baseUrl;

    @Value("${ai-helper.litellm.request-path}")
    private String llmRequestPath;

    @Value("${ai-helper.litellm.token-counter-path}")
    private String tokenCounterPath;

    @Value("${ai-helper.litellm.embeddings-path}")
    private String embeddingsPath;

    @Value("${ai-helper.litellm.transcriptions-path}")
    private String transcriptionsPath;

    @Value("${ai-helper.litellm.image-generations-path}")
    private String imageGenerationsPath;

    @Value("${ai-helper.litellm.speech-model}")
    private String speechModel;

    @Value("${ai-helper.litellm.video-model}")
    private String videoModel;

    @Value("${ai-helper.image-generation.timeout-seconds}")
    private int imageGenerationTimeoutSeconds;

    @Value("${ai-helper.observability.text-logging.timeout}")
    private Duration logSanitizationTimeout;

    private RestClient restClient;
    private RestClient tokenCounterClient;
    private RestClient imageGenerationClient;
    private RestClient logSanitizationClient;

    @PostConstruct
    void initialize() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(90));

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(baseUrl)
                .requestInterceptor(telemetryInterceptor)
                .defaultHeaders(headers -> headers.setBearerAuth(apiKey));

        restClient = builder.requestFactory(requestFactory).build();

        JdkClientHttpRequestFactory tokenCounterFactory = new JdkClientHttpRequestFactory(httpClient);
        tokenCounterFactory.setReadTimeout(Duration.ofSeconds(2));
        tokenCounterClient = builder.requestFactory(tokenCounterFactory)
                .build();

        JdkClientHttpRequestFactory imageGenerationFactory = new JdkClientHttpRequestFactory(httpClient);
        imageGenerationFactory.setReadTimeout(Duration.ofSeconds(imageGenerationTimeoutSeconds));
        imageGenerationClient = builder.requestFactory(imageGenerationFactory).build();

        JdkClientHttpRequestFactory logSanitizationFactory = new JdkClientHttpRequestFactory(httpClient);
        logSanitizationFactory.setReadTimeout(logSanitizationTimeout);
        logSanitizationClient = builder.requestFactory(logSanitizationFactory).build();
    }

    public Optional<String> redactLogTexts(String model, String systemPrompt, String payload, int maxTokens) {
        var system = new ChatMessageRequest();
        system.setRole("system");
        system.setContent(systemPrompt);
        var user = new ChatMessageRequest();
        user.setRole("user");
        user.setContent(payload);
        Map<String, Object> entrySchema = Map.of("type", "object", "additionalProperties", false,
                "properties", Map.of("text", Map.of("type", "string"), "category", Map.of("type", "string", "enum",
                                List.of("PERSON", "CONTACT", "ADDRESS", "IDENTIFIER", "FINANCIAL", "CREDENTIAL", "HEALTH", "PRIVATE"))),
                "required", List.of("text", "category"));
        Map<String, Object> schema = Map.of("type", "object", "additionalProperties", false,
                "properties", Map.of("input", Map.of("type", "array", "items", entrySchema),
                        "output", Map.of("type", "array", "items", entrySchema)),
                "required", List.of("input", "output"));
        Map<String, Object> format = Map.of("type", "json_schema", "json_schema",
                Map.of("name", "log_redactions", "strict", true, "schema", schema));
        var request = new LogRedactionRequestBody(model, List.of(system, user), maxTokens, format);
        ChatCompletionResponse response = logSanitizationClient.post().uri(llmRequestPath)
                .header("x-litellm-enable-message-redaction", "true")
                .contentType(MediaType.APPLICATION_JSON).body(request)
                .retrieve().body(ChatCompletionResponse.class);
        if (response == null || response.getChoices() == null || response.getChoices().isEmpty()) return Optional.empty();
        ChatCompletionChoice choice = response.getChoices().getFirst();
        if (!"stop".equals(choice.getFinishReason()) || choice.getMessage() == null) return Optional.empty();
        return Optional.ofNullable(choice.getMessage().getContent()).filter(content -> !content.isBlank());
    }

    public VideoGenerationResponse createVideo(VideoGenerationRequestBody request) {
        return requestMedia(videoModel, Map.of("operation", "create_video", "body", request), VideoGenerationResponse.class);
    }

    public VideoGenerationResponse getVideo(String id) {
        return requestMedia(videoModel, Map.of("operation", "get_video", "id", id), VideoGenerationResponse.class);
    }

    public byte[] downloadVideo(String id, int maxBytes) {
        JsonNode response = requestMedia(videoModel, Map.of("operation", "download_video", "id", id), JsonNode.class);
        byte[] video = Base64.getDecoder().decode(response.path("data").asString(""));
        if (video.length > maxBytes) throw new RestClientException("Видео превышает допустимый размер");
        return video;
    }

    public ImageGenerationResponse generateImage(String model, String prompt, String size) {
        return imageGenerationClient.post()
                .uri(imageGenerationsPath)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ImageGenerationRequestBody(model, prompt, size, 1))
                .retrieve()
                .body(ImageGenerationResponse.class);
    }

    public byte[] generateSpeech(String model, String text, String voice) {
        JsonNode response = requestMedia(speechModel, Map.of("operation", "speech", "body",
                new SpeechGenerationRequestBody(model, text, voice, "mp3")), JsonNode.class);
        return Base64.getDecoder().decode(response.path("data").asString(""));
    }

    private <T> T requestMedia(String model, Map<String, Object> command, Class<T> responseType) {
        String content = objectMapper.writeValueAsString(command);
        var message = new ChatMessageRequest();
        message.setRole("user");
        message.setContent(content);
        var request = new ChatCompletionRequestBody(model, List.of(message), 1, List.of(), null);
        ChatCompletionResponse response = restClient.post().uri(llmRequestPath)
                .contentType(MediaType.APPLICATION_JSON).body(request)
                .retrieve().body(ChatCompletionResponse.class);
        if (response == null || response.getChoices() == null || response.getChoices().isEmpty()
                || response.getChoices().getFirst().getMessage() == null) {
            throw new HttpMessageConversionException("Шлюз не вернул результат медиаоперации");
        }
        try {
            return objectMapper.readValue(response.getChoices().getFirst().getMessage().getContent(), responseType);
        } catch (RuntimeException failure) {
            throw new HttpMessageConversionException("Некорректный результат медиаоперации", failure);
        }
    }

    public Optional<ChatMessageResponse> request(String modelAlias, List<ChatMessageRequest> messages,
                                                 List<ChatToolDefinition> tools, int outputTokens) {
        return request(modelAlias, messages, tools, outputTokens, true, status -> {});
    }

    public Optional<ChatMessageResponse> request(String modelAlias, List<ChatMessageRequest> messages,
                                                 List<ChatToolDefinition> tools, int outputTokens,
                                                 boolean toolCallsAllowed, IntConsumer onHttpError) {
        String toolChoice = toolCallsAllowed || tools.isEmpty() ? null : NO_TOOL_CALLS;
        ChatCompletionRequestBody request = new ChatCompletionRequestBody(modelAlias, messages, outputTokens, tools, toolChoice);

        try {
            ResponseEntity<ChatCompletionResponse> reply = retrieveResponse(request);
            if (reply.getBody() == null && reply.getStatusCode().value() != 200) {
                return Optional.empty();
            }
            ChatMessageResponse response = extractMessage(reply.getBody());
            return Optional.of(response);
        } catch (RestClientException | HttpMessageConversionException failure) {
            String reason = failure.getClass().getSimpleName();
            if (failure instanceof RestClientResponseException responseError) {
                int status = responseError.getStatusCode().value();
                onHttpError.accept(status);
                reason = "HTTP " + status;
            }
            log.warn("LiteLLM не вернул ответ для модели {}: {}", modelAlias, reason);
            return Optional.empty();
        }
    }

    public Optional<String> transcribeAudio(String model, byte[] audio, String filename) {
        var fileHeaders = new HttpHeaders();
        fileHeaders.setContentDisposition(ContentDisposition.formData()
                .name("file")
                .filename(filename)
                .build());
        fileHeaders.setContentType(MediaTypeFactory.getMediaType(filename).orElse(MediaType.APPLICATION_OCTET_STREAM));

        var form = new LinkedMultiValueMap<String, Object>();
        form.add("model", model);
        form.add("file", new HttpEntity<>(new ByteArrayResource(audio), fileHeaders));

        JsonNode response = restClient.post()
                .uri(transcriptionsPath)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .retrieve()
                .body(JsonNode.class);

        return Optional.ofNullable(response)
                .map(body -> body.path("text"))
                .filter(JsonNode::isString)
                .map(JsonNode::asString)
                .map(String::strip)
                .filter(text -> !text.isEmpty());
    }

    public Optional<Integer> countInputTokens(String modelAlias, List<ChatMessageRequest> messages, List<ChatToolDefinition> tools) {
        try {
            TokenCountResponse response = tokenCounterClient.post()
                    .uri(tokenCounterPath)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new TokenCountRequest(modelAlias, messages, tools))
                    .retrieve()
                    .body(TokenCountResponse.class);

            return Optional.ofNullable(response)
                    .map(TokenCountResponse::getTotalTokens)
                    .filter(tokens -> tokens > 0);
        } catch (RestClientException | HttpMessageConversionException failure) {
            return Optional.empty();
        }
    }

    public Optional<float[]> embedInput(String model, String input) {
        try {
            EmbeddingResponse response = restClient.post()
                    .uri(embeddingsPath)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new EmbeddingRequest(model, input))
                    .retrieve()
                    .body(EmbeddingResponse.class);

            return Optional.ofNullable(response)
                    .map(EmbeddingResponse::getData)
                    .filter(data -> data.size() == 1)
                    .map(List::getFirst)
                    .map(EmbeddingData::getEmbedding);
        } catch (RestClientException | HttpMessageConversionException failure) {
            return Optional.empty();
        }
    }

    private ResponseEntity<ChatCompletionResponse> retrieveResponse(ChatCompletionRequestBody request) {
        return restClient.post()
                .uri(llmRequestPath)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toEntity(ChatCompletionResponse.class);
    }

    private ChatMessageResponse extractMessage(ChatCompletionResponse response) {
        ChatCompletionChoice choice = Optional.ofNullable(response)
                .map(ChatCompletionResponse::getChoices)
                .filter(choices -> !choices.isEmpty())
                .map(List::getFirst)
                .orElse(null);
        if (choice == null) {
            return new ChatMessageResponse();
        }

        ChatMessageResponse message = choice.getMessage() == null ? new ChatMessageResponse() : choice.getMessage();
        message.setFinishReason(choice.getFinishReason());
        if (message.getContent() != null && RAW_LLM_TOOL_CALL.matcher(message.getContent()).find()) {
            log.warn("Модель вернула служебный вызов DeepSeek в поле content");
            message.setContent(null);
        } else {
            String content = message.getContent();
            String answer = stripResponsePlanning(content);
            if (!Objects.equals(answer, content)) {
                log.warn("Модель вернула служебный текст в поле content");
                message.setContent(answer);
            }
        }
        return message;
    }

    static String stripResponsePlanning(String content) {
        if (content == null) {
            return null;
        }
        var marker = RESPONSE_PLANNING.matcher(content);
        if (!marker.find()) {
            return content;
        }
        String answer = content.substring(0, marker.start()).stripTrailing();
        return answer.isBlank() ? null : answer;
    }
}
