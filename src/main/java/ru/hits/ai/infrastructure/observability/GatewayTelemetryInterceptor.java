package ru.hits.ai.infrastructure.observability;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Context;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Добавляет телеметрию к HTTP-запросам через LLM-шлюз.
 */
@Component
@RequiredArgsConstructor
public class GatewayTelemetryInterceptor implements ClientHttpRequestInterceptor {

    private final OpenTelemetry openTelemetry;

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution) throws IOException {
        openTelemetry.getPropagators().getTextMapPropagator().inject(Context.current(), request.getHeaders(),
                (headers, key, value) -> headers.set(key, value));
        List<String> tags = new ArrayList<>();
        for (String key : List.of("channel", "session_id", "user_id")) {
            String value = MDC.get(key);
            if (value != null) tags.add(key + ":" + value);
        }
        Span span = Span.current();
        if (span.getSpanContext().isValid()) tags.add("trace_id:" + span.getSpanContext().getTraceId());
        if (!tags.isEmpty()) request.getHeaders().set("x-litellm-tags", String.join(",", tags));
        ClientHttpResponse response = execution.execute(request, body);
        span.setAttribute("http.response.status_code", response.getStatusCode().value());
        if (response.getStatusCode().isError()) span.setStatus(StatusCode.ERROR, "Gateway HTTP " + response.getStatusCode().value());
        return response;
    }
}
