package ru.hits.ai.client.litellm;

import jakarta.annotation.PostConstruct;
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
import tools.jackson.databind.JsonNode;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;

@Slf4j
@Component
public class LiteLlmClient {

    private static final String NO_TOOL_CALLS = "none";
    private static final Pattern RAW_LLM_TOOL_CALL = Pattern.compile(
            "^\\s*<｜DSML｜\\s*(?:tool_calls|calls|invoke)(?=\\s|>|$)");

    @Value("${ai-helper.litellm.master-key}")
    private String masterKey;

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

    @Value("${ai-helper.litellm.speech-path}")
    private String speechPath;

    @Value("${ai-helper.litellm.videos-path}")
    private String videosPath;

    @Value("${ai-helper.image-generation.timeout-seconds}")
    private int imageGenerationTimeoutSeconds;

    private RestClient restClient;
    private RestClient tokenCounterClient;
    private RestClient imageGenerationClient;

    @PostConstruct
    void initialize() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(90));

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeaders(headers -> headers.setBearerAuth(masterKey));

        restClient = builder.requestFactory(requestFactory).build();

        JdkClientHttpRequestFactory tokenCounterFactory = new JdkClientHttpRequestFactory(httpClient);
        tokenCounterFactory.setReadTimeout(Duration.ofSeconds(2));
        tokenCounterClient = builder.requestFactory(tokenCounterFactory)
                .build();

        JdkClientHttpRequestFactory imageGenerationFactory = new JdkClientHttpRequestFactory(httpClient);
        imageGenerationFactory.setReadTimeout(Duration.ofSeconds(imageGenerationTimeoutSeconds));
        imageGenerationClient = builder.requestFactory(imageGenerationFactory).build();
    }

    public VideoGenerationResponse createVideo(VideoGenerationRequestBody request) {
        return restClient.post().uri(videosPath)
                .contentType(MediaType.APPLICATION_JSON).body(request)
                .retrieve().body(VideoGenerationResponse.class);
    }

    public VideoGenerationResponse getVideo(String id) {
        return restClient.get().uri(videosPath + "/{id}", id)
                .retrieve().body(VideoGenerationResponse.class);
    }

    public byte[] downloadVideo(String id, int maxBytes) {
        return restClient.get().uri(videosPath + "/{id}/content", id)
                .exchange((request, response) -> {
                    if (!response.getStatusCode().is2xxSuccessful()) {
                        throw new RestClientResponseException("Ошибка скачивания видео", response.getStatusCode(),
                                response.getStatusText(), response.getHeaders(), null, null);
                    }
                    byte[] video = response.getBody().readNBytes(maxBytes + 1);
                    if (video.length > maxBytes) throw new RestClientException("Видео превышает допустимый размер");
                    return video;
                });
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
        return restClient.post()
                .uri(speechPath)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new SpeechGenerationRequestBody(model, text, voice, "mp3"))
                .retrieve()
                .body(byte[].class);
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
        }
        return message;
    }
}
