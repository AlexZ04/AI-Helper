package ru.hits.ai.infrastructure.litellm;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import ru.hits.ai.application.models.litellm.*;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

@Component
public class LiteLlmClient {

    @Value("${ai-helper.litellm.master-key}")
    private String masterKey;

    @Value("${ai-helper.litellm.base-url}")
    private String baseUrl;

    @Value("${ai-helper.litellm.request-path}")
    private String llmRequestPath;

    @Value("${ai-helper.litellm.token-counter-path}")
    private String tokenCounterPath;

    private RestClient restClient;
    private RestClient tokenCounterClient;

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
    }

    public Optional<ChatMessageResponse> request(String modelAlias, List<ChatMessageRequest> messages,
                                                 List<ChatToolDefinition> tools, int outputTokens, int estimatedInputTokens) {
        ChatCompletionRequestBody request = new ChatCompletionRequestBody(modelAlias, messages, outputTokens, tools);

        try {
            return processResponse(retrieveResponse(request));
        } catch (RestClientException | HttpMessageConversionException failure) {
            return Optional.empty();
        }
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

    private ChatCompletionResponse retrieveResponse(ChatCompletionRequestBody request) {
        return restClient.post()
                .uri(llmRequestPath)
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
