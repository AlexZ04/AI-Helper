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
    public final String AGENT_UNAVAILABLE = "Не удалось получить ответ агента. Попробуй ещё раз позже.";
    public final String MODEL_PAYMENT_REQUIRED =
            "Модель недоступна из-за ограничений оплаты. Проверь баланс OpenRouter или лимит API-ключа.";
    public final String AGENT_EMPTY_ANSWER = "Модель остановилась на этапе подготовки ответа и вернула пустой текст.";
    public final String AGENT_FINAL_ANSWER_UNAVAILABLE =
            "Агент дошёл до обработки результатов инструментов, но итоговый ответ модели получить не удалось.";
    public final String AGENT_ANSWER_INCOMPLETE = "Ответ прервался. Выше — часть, которую удалось получить.";
    public final String SHOPPING_ANSWER_UNAVAILABLE =
            "Поиск завершён, но модель не смогла оформить проверяемую подборку со ссылками и статусом отзывов.";
    public final String MEMORY_UPDATED_NOTICE = "Память обновлена";
    public final String SKILL_LOADED_NOTICE = "Загружен скилл: %s";

    public final String NEW_SESSION_BUTTON = "Новая сессия";
    public final String LIST_SESSIONS_BUTTON = "Список сессий";
    public final String CHANGE_MODEL_BUTTON = "Сменить модель";
    public final String CURRENT_MODEL_BUTTON = "Текущая модель";
    public final String HELP_BUTTON = "Помощь";

    public final String COMMANDS_HEADER = "Доступные команды:\n";
    public final String UNKNOWN_COMMAND = "Неизвестная команда.";
    public final String NEW_SESSION_CREATED = "Новая сессия создана";
    public final String NO_SESSIONS = "Сессий пока нет. Чтобы создать диалог, отправьте сообщение или /new_session";
    public final String SESSIONS_PAGE_HEADER = "Сессии · страница %d";
    public final String SESSIONS_PAGE_USAGE = "Укажи положительный номер страницы, например /sessions 2.";
    public final String SESSIONS_PAGE_NOT_FOUND = "На этой странице нет сессий. Вернись к началу через /sessions.";
    public final String CURRENT_SESSION_MARKER = " (текущая)";
    public final String CURRENT_SESSION_DETAILS = "Текущая сессия\n%s";
    public final String NO_ACTIVE_SESSION = "Активной сессии пока нет. Отправьте сообщение, /new_session или выберите диалог через /sessions.";
    public final String SWITCH_SESSION_USAGE = "Укажите название через /switch_session <название> или выберите сессию через /sessions.";
    public final String DUPLICATE_SESSION_TITLES = "Есть несколько сессий с таким названием. Выберите нужную.";
    public final String MORE_SESSIONS = "Ещё";
    public final String SESSION_OPENED = "Открыта сессия «%s».";
    public final String SESSION_NOT_FOUND = "Сессия не найдена. Проверьте название или откройте /sessions.";

    public final String CHOOSE_MODEL_FAMILY = "Выберите семейство модели для текущей сессии.";
    public final String CHOOSE_MODEL = "Выберите модель %s";
    public final String CURRENT_MODEL_MARKER = " (текущая)";
    public final String ALL_MODEL_FAMILIES = "Все семейства";
    public final String MODEL_CHANGED = "Для текущей сессии выбрана %s.";
    public final String UNKNOWN_MODEL = "Модель не найдена. Откройте /change_model и выберите вариант из списка.";
    public final String CURRENT_MODEL = "Текущая модель: %s";
}
