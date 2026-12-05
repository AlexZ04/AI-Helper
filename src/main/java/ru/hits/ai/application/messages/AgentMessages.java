package ru.hits.ai.application.messages;

import lombok.experimental.UtilityClass;

@UtilityClass
public class AgentMessages {

    public final String AGENT_UNAVAILABLE = "Не удалось получить ответ агента. Попробуй ещё раз позже.";
    public final String MODEL_PAYMENT_REQUIRED =
            "Модель недоступна из-за ограничений оплаты. Проверь баланс OpenRouter или лимит API-ключа.";
    public final String AGENT_EMPTY_ANSWER = "Модель остановилась на этапе подготовки ответа и вернула пустой текст.";
    public final String AGENT_FINAL_ANSWER_UNAVAILABLE =
            "Агент дошёл до обработки результатов инструментов, но итоговый ответ модели получить не удалось.";
    public final String AGENT_ANSWER_INCOMPLETE = "Ответ прервался. Выше — часть, которую удалось получить.";
    public final String MEMORY_UPDATED_NOTICE = "Память обновлена";
    public final String SKILL_LOADED_NOTICE = "Загружен скилл: %s";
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
