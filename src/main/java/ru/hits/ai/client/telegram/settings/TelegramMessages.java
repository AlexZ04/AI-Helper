package ru.hits.ai.client.telegram.settings;

import lombok.experimental.UtilityClass;

@UtilityClass
public class TelegramMessages {

    public final String ACCESS_GRANTED = "Доступ разрешён";
    public final String ACCESS_KEY_REQUIRED = "Для начала взаимодействия отправь ключ агента следующим сообщением.";
    public final String INVALID_KEY = "Ключ неверный! Для продолжения взаимодействия введите ключ агента";
    public final String TOO_MANY_ATTEMPTS = "Слишком много попыток. Попробуйте позже.";
    public final String AGENT_TEXT_REQUIRED = "Отправь текст, голосовое сообщение или изображение PNG/JPEG. К изображению можно добавить вопрос в подписи.";
    public final String VOICE_TRANSCRIBING = "Расшифровываю голосовое сообщение";
    public final String VOICE_TOO_LONG = "Голосовое сообщение слишком длинное. Максимум — %d с.";
    public final String VOICE_TOO_LARGE = "Голосовое сообщение слишком большое.";
    public final String VOICE_EMPTY = "Не удалось распознать речь. Запиши сообщение заново или отправь текст.";
    public final String VOICE_FORMAT_UNSUPPORTED = "Формат голосового сообщения не поддерживается.";
    public final String VOICE_DOWNLOAD_FAILED = "Не удалось загрузить голосовое сообщение.";
    public final String VOICE_DOWNLOAD_INTERRUPTED = "Загрузка голосового сообщения прервана.";
    public final String VOICE_TRANSCRIPTION_FAILED = "Не удалось расшифровать голосовое сообщение. Попробуй позже или отправь текст.";

    public final String NEW_SESSION_BUTTON = "Новая сессия";
    public final String LIST_SESSIONS_BUTTON = "Список сессий";
    public final String CHANGE_MODEL_BUTTON = "Сменить модель";
    public final String CURRENT_MODEL_BUTTON = "Текущая модель";
    public final String HELP_BUTTON = "Помощь";
    public final String HELP_ATTACHMENTS = "Можно отправить фото или файл PNG/JPEG до 10 МБ и 20 мегапикселей. "
            + "В подписи напиши вопрос. Без подписи я опишу изображение.";
}
