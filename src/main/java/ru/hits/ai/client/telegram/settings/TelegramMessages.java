package ru.hits.ai.client.telegram.settings;

import lombok.experimental.UtilityClass;

@UtilityClass
public class TelegramMessages {

    public final String ACCESS_GRANTED = "Доступ разрешён";
    public final String START_MESSAGE_FOR_AUTHORIZED_PERSON = "Привет! Я агент";
    public final String INVALID_KEY = "Ключ неверный! Для продолжения взаимодействия введите ключ агента";
    public final String TOO_MANY_ATTEMPTS = "Слишком много попыток. Попробуйте позже.";
    public final String AGENT_TEXT_REQUIRED = "Отправь текстовое сообщение.";
    public final String AGENT_UNAVAILABLE = "Не удалось получить ответ агента. Попробуй ещё раз позже.";
}
