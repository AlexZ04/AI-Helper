package ru.hits.ai.client.cli.settings;

import lombok.experimental.UtilityClass;

import java.util.Set;

@UtilityClass
public class CliMessages {

    public final String EXIT_COMMAND = "/exit";
    public final Set<String> EXIT_COMMANDS = Set.of(EXIT_COMMAND, "/quit");
    public final String BANNER = "AI-Helper CLI";
    public final String HINT = "/help покажет список доступных команд, /exit завершит работу.";
    public final String PROMPT = "> ";
    public final String HELP_ATTACHMENTS =
            "Чтобы приложить изображение PNG/JPEG до 10 МБ и 20 мегапикселей, укажите путь к файлу через @, "
            + "например @C:\\shots\\diagram.png или @\"C:\\Мои документы\\diagram.png\". Путь с пробелами заключайте в кавычки.";
    public final String EXIT_DESCRIPTION = "Завершить работу CLI.";
    public final String SESSION_STATUS = "Диалог: «%s» · модель: %s";
    public final String EMPTY_SESSION_STATUS = "Диалог начнётся с первым сообщением · модель: %s";
    public final String CHOOSE_OPTION = "Введите номер варианта:";
    public final String NO_OPTION = "Варианта с номером %s нет. Введите номер из списка или новое сообщение.";
    public final String VERIFY_TELEGRAM_COMMAND = "/verify_telegram";
    public final String VERIFY_TELEGRAM_DESCRIPTION = "Подтвердить Telegram для уведомлений.";
    public final String REMINDERS_TO_TELEGRAM = "Напоминания из CLI доставляются в ваш Telegram.";
    public final String REMINDERS_UNAVAILABLE =
            "Чтобы получать напоминания, подтвердите Telegram командой /verify_telegram.";
    public final String IMAGE_UNREADABLE = "Не удалось прочитать изображение %s. Нужен файл PNG/JPEG до 10 МБ и 20 мегапикселей.";
    public final String IMAGE_SAVED = "Изображение сохранено: %s";
    public final String SPEECH_SAVED = "Озвучка сохранена: %s";
    public final String FILE_SAVE_FAILED = "Не удалось сохранить файл %s. Он остался в истории диалога.";
}
