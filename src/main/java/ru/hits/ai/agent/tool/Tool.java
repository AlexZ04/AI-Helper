package ru.hits.ai.agent.tool;

import ru.hits.ai.application.models.tool.ToolExecutionContext;
import tools.jackson.databind.JsonNode;

import java.util.Map;

/**
 * Описывает схему аргументов инструмента для модели и его вызов внутри агента.
 */
public interface Tool {

    String getName();

    String getDescription();

    Map<String, Object> getParameters();

    String execute(JsonNode arguments, ToolExecutionContext context);
}
