package ru.hits.ai.infrastructure.observability;

import io.micrometer.tracing.Tracer;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import ru.hits.ai.application.models.litellm.ChatToolCall;
import ru.hits.ai.application.models.litellm.VideoGenerationRequestBody;
import ru.hits.ai.application.models.litellm.ChatMessageRequest;
import ru.hits.ai.application.models.agent.AgentResponse;

import java.util.Map;
import java.util.Optional;

/**
 * Трассирует запросы агента, вызовы инструментов и обращения к LLM-шлюзу.
 */
@Slf4j
@Aspect
@Component
@Order(0)
@RequiredArgsConstructor
public class AgentTelemetryAspect {

    private final Tracer tracer;
    private final ObjectProvider<TraceTextSanitizer> textSanitizer;
    private final TelemetryPrivacyService privacy;

    @Around("execution(* ru.hits.ai.agent.Agent.respondWithNotifications(..))")
    public Object traceAgent(ProceedingJoinPoint call) throws Throwable {
        Map<String, String> previous = MDC.getCopyOfContextMap();
        Object[] arguments = call.getArgs();
        MDC.put("session_id", arguments[0].toString());
        MDC.put("channel", arguments[2].toString());
        if (arguments[3] != null) MDC.put("user_id", privacy.userAlias(arguments[2].toString(), arguments[3].toString()));
        try {
            return trace(call, "agent.request", "AGENT");
        } finally {
            if (previous == null) MDC.clear();
            else MDC.setContextMap(previous);
        }
    }

    @Around("execution(* ru.hits.ai.application.service.tool.ToolExecutorService.executeTool(..))")
    public Object traceTool(ProceedingJoinPoint call) throws Throwable {
        var toolCall = (ChatToolCall) call.getArgs()[0];
        String name = toolCall.getFunction() == null ? "invalid" : toolCall.getFunction().getName();
        return trace(call, "tool." + name, "TOOL");
    }

    @Around("execution(public * ru.hits.ai.client.litellm.LiteLlmClient.*(..))")
    public Object traceGateway(ProceedingJoinPoint call) throws Throwable {
        String method = call.getSignature().getName();
        String kind = switch (method) {
            case "embedInput" -> "EMBEDDING";
            case "countInputTokens", "getVideo", "downloadVideo" -> "CHAIN";
            default -> "LLM";
        };
        return trace(call, "gateway." + method, kind);
    }

    @Around("execution(* ru.hits.ai.infrastructure.scheduler.ReminderExecutor.execute(..)) || "
            + "execution(* ru.hits.ai.infrastructure.scheduler.VideoGenerationExecutor.execute(..)) || "
            + "execution(* ru.hits.ai.application.service.calendar.CalendarSyncService.syncOnSchedule(..))")
    public Object traceBackgroundTask(ProceedingJoinPoint call) throws Throwable {
        String name = switch (call.getSignature().getDeclaringType().getSimpleName()) {
            case "ReminderExecutor" -> "task.reminder.execute";
            case "VideoGenerationExecutor" -> "task.video.poll";
            default -> "task.calendar.sync";
        };
        return trace(call, name, "CHAIN");
    }

    private Object trace(ProceedingJoinPoint call, String name, String kind) throws Throwable {
        var span = tracer.nextSpan().name(name).start();
        long start = System.nanoTime();
        Span otelSpan = null;
        try (var scope = tracer.withSpan(span)) {
            otelSpan = Span.current().setAttribute("openinference.span.kind", kind);
            copyAttribute(otelSpan, "session_id", "session.id");
            copyAttribute(otelSpan, "user_id", "user.id");
            copyAttribute(otelSpan, "channel", "ai_helper.channel");
            if (name.startsWith("task.")) {
                otelSpan.setAttribute("ai_helper.channel", "background");
                if (call.getArgs().length > 0) otelSpan.setAttribute("ai_helper.task.id", call.getArgs()[0].toString());
            }
            if ("TOOL".equals(kind)) otelSpan.setAttribute("tool.name", name.substring(5));
            if (name.startsWith("gateway.") && call.getArgs().length > 0 && call.getArgs()[0] instanceof String model
                    && !name.endsWith("getVideo") && !name.endsWith("downloadVideo")) {
                otelSpan.setAttribute("llm.model_name", model);
            }
            if (call.getArgs().length > 0 && call.getArgs()[0] instanceof VideoGenerationRequestBody request) {
                otelSpan.setAttribute("llm.model_name", request.getModel());
            }
            Object result = call.proceed();
            if ("AGENT".equals(kind) && result instanceof AgentResponse response) recordTurn(otelSpan, call.getArgs(), response);
            if (result instanceof Optional<?> optional && optional.isEmpty()) {
                otelSpan.setStatus(StatusCode.ERROR, "No gateway result");
            }
            log.atInfo().addKeyValue("event", "operation.completed").addKeyValue("operation", name)
                    .addKeyValue("duration_ms", (System.nanoTime() - start) / 1_000_000).log("Выполнена операция");
            return result;
        } catch (Throwable failure) {
            if (otelSpan != null) otelSpan.setStatus(StatusCode.ERROR, failure.getClass().getSimpleName());
            span.tag("error.type", failure.getClass().getSimpleName());
            log.atWarn().addKeyValue("event", "operation.failed").addKeyValue("operation", name)
                    .addKeyValue("error_type", failure.getClass().getSimpleName())
                    .addKeyValue("duration_ms", (System.nanoTime() - start) / 1_000_000).log("Ошибка операции");
            throw failure;
        } finally {
            span.end();
        }
    }

    private void recordTurn(Span span, Object[] arguments, AgentResponse response) {
        try {
            String input = arguments[1] instanceof ChatMessageRequest message ? message.getContent() : (String) arguments[1];
            textSanitizer.getObject().sanitize(input, response.getText().orElse("")).ifPresent(turn -> {
                span.setAttribute("input.value", turn.getInput());
                span.setAttribute("input.mime_type", "text/plain");
                span.setAttribute("output.value", turn.getOutput());
                span.setAttribute("output.mime_type", "text/plain");
                span.setAttribute("ai_helper.text_logging.status", turn.getStatus());
                span.setAttribute("ai_helper.text_logging.redactions", turn.getRedactionCount());
                if (turn.getStatus().equals("sanitized")) {
                    log.atInfo().addKeyValue("event", "agent.turn.sanitized")
                            .addKeyValue("input", turn.getInput()).addKeyValue("output", turn.getOutput())
                            .addKeyValue("redaction_count", turn.getRedactionCount()).log("Подготовлен журнал диалога");
                }
            });
        } catch (RuntimeException failure) {
            span.setAttribute("ai_helper.text_logging.status", "omitted");
            log.atWarn().addKeyValue("event", "telemetry.text_omitted")
                    .addKeyValue("error_type", failure.getClass().getSimpleName()).log("Текст исключён из телеметрии");
        }
    }

    private void copyAttribute(Span span, String mdcKey, String attribute) {
        String value = MDC.get(mdcKey);
        if (value != null) span.setAttribute(attribute, value);
    }
}
