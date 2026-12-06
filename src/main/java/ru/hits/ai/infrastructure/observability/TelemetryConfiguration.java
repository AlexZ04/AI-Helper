package ru.hits.ai.infrastructure.observability;

import io.opentelemetry.context.Context;
import io.micrometer.observation.ObservationPredicate;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;
import org.springframework.scheduling.support.ScheduledTaskObservationContext;

import java.util.Map;

/**
 * Передаёт контекст трассировки и логирования в асинхронные задачи.
 */
@Configuration
public class TelemetryConfiguration {

    @Bean
    public ObservationPredicate scheduledTaskObservationPredicate() {
        return (name, context) -> !(context instanceof ScheduledTaskObservationContext);
    }

    @Bean
    public TaskDecorator telemetryTaskDecorator() {
        return task -> {
            Context parent = Context.current();
            Map<String, String> captured = MDC.getCopyOfContextMap();
            return () -> {
                Map<String, String> previous = MDC.getCopyOfContextMap();
                try (var scope = parent.makeCurrent()) {
                    restoreMdc(captured);
                    task.run();
                } finally {
                    restoreMdc(previous);
                }
            };
        };
    }

    private void restoreMdc(Map<String, String> context) {
        if (context == null) MDC.clear();
        else MDC.setContextMap(context);
    }
}
