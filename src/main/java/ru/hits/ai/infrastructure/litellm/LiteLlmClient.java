package ru.hits.ai.infrastructure.litellm;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import ru.hits.ai.application.models.litellm.ChatCompletionChoice;
import ru.hits.ai.application.models.litellm.ChatCompletionRequestBody;
import ru.hits.ai.application.models.litellm.ChatCompletionResponse;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.litellm.ChatMessageResponse;
import ru.hits.ai.application.models.litellm.ChatToolDefinition;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

@Slf4j
@Component
public class LiteLlmClient {

    @Value("${ai-helper.litellm.base-url}")
    private String baseUrl;

    @Value("${ai-helper.litellm.request-path}")
    private String requestPath;

    @Value("${ai-helper.litellm.master-key}")
    private String masterKey;

    @Value("${ai-helper.litellm.model}")
    private String model;

    @Value("${ai-helper.litellm.max-output-tokens}")
    private int maxOutputTokens;

    private RestClient restClient;

    @PostConstruct
    void initialize() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(90));

        restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .defaultHeaders(headers -> headers.setBearerAuth(masterKey))
                .build();
    }

    public Optional<ChatMessageResponse> request(List<ChatMessageRequest> messages, List<ChatToolDefinition> tools) {
        return request(model, messages, tools);
    }

    public Optional<ChatMessageResponse> request(String modelAlias, List<ChatMessageRequest> messages, List<ChatToolDefinition> tools) {
        ChatCompletionRequestBody request = new ChatCompletionRequestBody(modelAlias, messages, maxOutputTokens, tools);

        try {
            return processResponse(retrieveResponse(request));

        } catch (RestClientException | HttpMessageConversionException failure) {
            String reason = failure instanceof RestClientResponseException responseError
                    ? "HTTP " + responseError.getStatusCode().value()
                    : failure.getClass().getSimpleName();
            log.warn("Не удалось получить ответ от LiteLLM: {}", reason);
            return Optional.empty();
        }
    }

    private ChatCompletionResponse retrieveResponse(ChatCompletionRequestBody request) {
        return restClient.post()
                .uri(requestPath)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(ChatCompletionResponse.class);
    }

    private Optional<ChatMessageResponse> processResponse(ChatCompletionResponse response) {
        return Optional.ofNullable(response)
                .map(ChatCompletionResponse::getChoices)
                .filter(choices -> !choices.isEmpty())
                .map(List::getFirst)
                .map(ChatCompletionChoice::getMessage);
    }
}
