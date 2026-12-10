package ua.ctfradar

import java.util.Locale

/** In-app translations. Index: 0 = ru, 1 = uk, 2 = en. */
object L {
    val codes = listOf("ru", "uk", "en")
    val names = listOf("Русский", "Українська", "English")

    var lang = 0
    val locale: Locale get() = Locale.forLanguageTag(codes[lang])

    fun t(key: String): String = map[key]?.get(lang) ?: key
    fun f(key: String, vararg args: Any): String = String.format(locale, t(key), *args)

    fun defaultFor(systemLang: String): Int = when (systemLang) {
        "uk" -> 1
        "ru", "be", "kk" -> 0
        else -> 2
    }

    private val map: Map<String, List<String>> = mapOf(
        "updated" to listOf("Обновлено %s", "Оновлено %s", "Updated %s"),
        "updating" to listOf("Обновление…", "Оновлення…", "Updating…"),
        "offline" to listOf("Нет сети · данные от %s", "Немає мережі · дані від %s", "Offline · data from %s"),
        "no_conn" to listOf("Нет подключения", "Немає з'єднання", "No connection"),
        "refresh_failed" to listOf(
            "Не удалось обновить, показаны сохранённые данные",
            "Не вдалося оновити, показано збережені дані",
            "Couldn't update, showing saved data"
        ),

        "next_up" to listOf("Ближайший", "Найближчий", "Up next"),
        "live_now" to listOf("Идёт сейчас", "Триває зараз", "Live now"),
        "more" to listOf("Подробнее", "Детальніше", "Details"),

        "stat_live" to listOf("идут сейчас", "тривають", "live now"),
        "stat_week" to listOf("за 7 дней", "за 7 днів", "next 7 days"),
        "stat_total" to listOf("впереди", "попереду", "upcoming"),

        "search_hint" to listOf("Название, организатор, город", "Назва, організатор, місто", "Name, organizer, city"),

        "tab_all" to listOf("Все", "Усі", "All"),
        "tab_live" to listOf("Сейчас", "Зараз", "Live"),
        "tab_online" to listOf("Онлайн", "Онлайн", "Online"),
        "tab_onsite" to listOf("Очные", "Очні", "Onsite"),
        "tab_ua" to listOf("Украина", "Україна", "Ukraine"),
        "tab_fav" to listOf("Избранное", "Обране", "Saved"),

        "sec_live" to listOf("Идут сейчас", "Тривають зараз", "Live now"),
        "sec_today" to listOf("Сегодня", "Сьогодні", "Today"),
        "sec_tomorrow" to listOf("Завтра", "Завтра", "Tomorrow"),
        "sec_week" to listOf("На этой неделе", "Цього тижня", "This week"),

        "in" to listOf("через %s", "через %s", "in %s"),
        "live_left" to listOf("идёт · ещё %s", "триває · ще %s", "live · %s left"),
        "to_start" to listOf("До старта", "До старту", "Starts in"),
        "to_end" to listOf("До конца", "До кінця", "Ends in"),

        "u_d" to listOf("д", "д", "d"),
        "u_h" to listOf("ч", "год", "h"),
        "u_m" to listOf("мин", "хв", "min"),
        "c_days" to listOf("дней", "днів", "days"),
        "c_hours" to listOf("часов", "годин", "hours"),
        "c_min" to listOf("минут", "хвилин", "min"),
        "c_sec" to listOf("секунд", "секунд", "sec"),

        "online" to listOf("Онлайн", "Онлайн", "Online"),
        "onsite" to listOf("Очно", "Очно", "Onsite"),
        "weight" to listOf("вес", "вага", "weight"),
        "teams_short" to listOf("ком.", "ком.", "teams"),

        "start" to listOf("Начало", "Початок", "Starts"),
        "end" to listOf("Окончание", "Завершення", "Ends"),
        "duration" to listOf("Длительность", "Тривалість", "Duration"),
        "where" to listOf("Участие", "Участь", "Location"),
        "format" to listOf("Формат", "Формат", "Format"),
        "weight_full" to listOf("Вес на CTFtime", "Вага на CTFtime", "CTFtime weight"),
        "teams" to listOf("Команд", "Команд", "Teams"),
        "who" to listOf("Кто может играть", "Хто може грати", "Who can play"),
        "organizer" to listOf("Организатор", "Організатор", "Organizer"),
        "description" to listOf("Описание", "Опис", "Description"),
        "tz_note" to listOf(
            "Время по часовому поясу телефона (%s). Данные: CTFtime.",
            "Час за часовим поясом телефону (%s). Дані: CTFtime.",
            "Times in your phone's time zone (%s). Data: CTFtime."
        ),

        "btn_calendar" to listOf("В календарь", "У календар", "Add to calendar"),
        "btn_site" to listOf("Сайт соревнования", "Сайт змагання", "Event website"),
        "btn_ctftime" to listOf("Страница CTFtime", "Сторінка CTFtime", "CTFtime page"),
        "back" to listOf("Назад", "Назад", "Back"),
        "fav_added" to listOf("Добавлено в избранное", "Додано до обраного", "Saved"),
        "fav_removed" to listOf("Убрано из избранного", "Прибрано з обраного", "Removed"),
        "no_calendar" to listOf("Не найдено приложение календаря", "Не знайдено застосунок календаря", "No calendar app found"),
        "no_link" to listOf("Не удалось открыть ссылку", "Не вдалося відкрити посилання", "Couldn't open the link"),

        "e_loading_t" to listOf("Загружаем расписание", "Завантажуємо розклад", "Loading schedule"),
        "e_loading_s" to listOf("Получаем список соревнований с CTFtime", "Отримуємо список змагань з CTFtime", "Fetching events from CTFtime"),
        "e_noconn_t" to listOf("Нет данных", "Немає даних", "No data"),
        "e_noconn_s" to listOf(
            "Проверьте подключение к интернету и попробуйте ещё раз",
            "Перевірте підключення до інтернету та спробуйте ще раз",
            "Check your internet connection and try again"
        ),
        "retry" to listOf("Повторить", "Повторити", "Retry"),
        "e_search_t" to listOf("Ничего не найдено", "Нічого не знайдено", "Nothing found"),
        "e_search_s" to listOf("Измените запрос или выберите другой фильтр", "Змініть запит або оберіть інший фільтр", "Try another search or filter"),
        "e_fav_t" to listOf("Избранное пусто", "Обране порожнє", "Nothing saved yet"),
        "e_fav_s" to listOf("Откройте соревнование и отметьте его звёздочкой", "Відкрийте змагання та позначте його зірочкою", "Open an event and tap the star"),
        "e_live_t" to listOf("Сейчас ничего не идёт", "Зараз нічого не триває", "Nothing live right now"),
        "e_live_s" to listOf("Ближайшие соревнования во вкладке «Все»", "Найближчі змагання у вкладці «Усі»", "Upcoming events are under All"),
        "e_cat_t" to listOf("Пока пусто", "Поки порожньо", "Nothing here yet"),
        "e_cat_s" to listOf("В этой категории нет предстоящих соревнований", "У цій категорії немає майбутніх змагань", "No upcoming events in this category"),
        "e_ua_t" to listOf("Нет событий", "Немає подій", "No events"),
        "e_ua_s" to listOf("Очных CTF в Украине пока нет. Хакатоны — по кнопке с кубком вверху", "Очних CTF в Україні поки немає. Хакатони — за кнопкою з кубком угорі", "No onsite CTFs in Ukraine yet. Hackathons are behind the trophy button"),
        "h_title" to listOf("Хакатоны", "Хакатони", "Hackathons"),
        "h_refresh" to listOf("Обновить", "Оновити", "Refresh"),
        "h_in_days" to listOf("Через %d дн.", "Через %d дн.", "In %d d"),
        "h_source" to listOf("Источник: календарь DOU.ua", "Джерело: календар DOU.ua", "Source: DOU.ua calendar"),
        "h_loading" to listOf("Ищем хакатоны…", "Шукаємо хакатони…", "Looking for hackathons…"),
        "h_error" to listOf("Не удалось загрузить", "Не вдалося завантажити", "Couldn't load"),
        "h_empty" to listOf("Пока нет анонсов", "Поки немає анонсів", "No announcements yet"),
        "h_empty_s" to listOf("В календаре DOU нет ближайших хакатонов", "У календарі DOU немає найближчих хакатонів", "The DOU calendar has no upcoming hackathons"),
        "h_w_empty" to listOf("Нажмите, чтобы обновить", "Натисніть, щоб оновити", "Tap to refresh"),

        "settings" to listOf("Настройки", "Налаштування", "Settings"),
        "theme" to listOf("Оформление", "Оформлення", "Appearance"),
        "theme_system" to listOf("Как в системе", "Як у системі", "System default"),
        "theme_light" to listOf("Светлая", "Світла", "Light"),
        "theme_dark" to listOf("Тёмная", "Темна", "Dark"),
        "language" to listOf("Язык", "Мова", "Language"),
        "platforms" to listOf("Другие площадки", "Інші майданчики", "Other platforms"),
        "platforms_note" to listOf(
            "Открытый API для расписания есть только у CTFtime, поэтому эти площадки открываются в браузере. Большинство их соревнований также публикуется на CTFtime и уже есть в списке.",
            "Відкритий API для розкладу є лише в CTFtime, тому ці майданчики відкриваються в браузері. Більшість їхніх змагань також публікується на CTFtime і вже є в списку.",
            "Only CTFtime offers a public schedule API, so these platforms open in your browser. Most of their events are also listed on CTFtime and already appear here."
        ),
        "about" to listOf("О приложении", "Про застосунок", "About"),
        "about_text" to listOf(
            "CTF Radar показывает предстоящие соревнования по кибербезопасности. Последний загруженный список хранится на устройстве и открывается без интернета.",
            "CTF Radar показує майбутні змагання з кібербезпеки. Останній завантажений список зберігається на пристрої та відкривається без інтернету.",
            "CTF Radar shows upcoming cybersecurity competitions. The last downloaded list is stored on your device and works offline."
        ),
        "version" to listOf("Версия", "Версія", "Version"),

        "r_open" to listOf("Открыто для всех", "Відкрито для всіх", "Open to everyone"),
        "r_academic" to listOf("Только студенты", "Лише студенти", "Students only"),
        "r_preq" to listOf("По итогам отбора", "За результатами відбору", "Prequalified teams"),
        "r_hs" to listOf("Только школьники", "Лише школярі", "High school only"),
        "r_inv" to listOf("По приглашению", "За запрошенням", "Invite only"),
        "r_ind" to listOf("Индивидуальное участие", "Індивідуальна участь", "Individual"),

        "tab_past" to listOf("Архив", "Архів", "Archive"),
        "ended" to listOf("Завершён", "Завершено", "Ended"),
        "ended_ago" to listOf("завершён %s назад", "завершено %s тому", "ended %s ago"),
        "btn_writeups" to listOf("Райтапы и задания", "Райтапи та завдання", "Writeups & tasks"),
        "btn_results" to listOf("Результаты", "Результати", "Results"),
        "e_past_loading_t" to listOf("Загружаем архив", "Завантажуємо архів", "Loading archive"),
        "e_past_loading_s" to listOf("Соревнования за последние два месяца", "Змагання за останні два місяці", "Events from the last two months"),
        "e_past_t" to listOf("Архив пуст", "Архів порожній", "Archive is empty"),
        "e_past_s" to listOf("Не удалось загрузить прошедшие соревнования", "Не вдалося завантажити минулі змагання", "Couldn't load past events"),
        "e_day_t" to listOf("В этот день ничего нет", "Цього дня нічого немає", "Nothing on this day"),
        "e_day_s" to listOf("Нажмите на день ещё раз, чтобы снять выбор", "Натисніть на день ще раз, щоб зняти вибір", "Tap the day again to clear it"),
        "e_filter_t" to listOf("Фильтры скрыли всё", "Фільтри приховали все", "Filters hid everything"),
        "e_filter_s" to listOf("Ослабьте условия или сбросьте фильтры", "Послабте умови або скиньте фільтри", "Relax the conditions or reset filters"),

        "pull" to listOf("Потяните, чтобы обновить", "Потягніть, щоб оновити", "Pull to refresh"),
        "release" to listOf("Отпустите для обновления", "Відпустіть для оновлення", "Release to refresh"),

        "filters" to listOf("Фильтры", "Фільтри", "Filters"),
        "f_format" to listOf("Формат", "Формат", "Format"),
        "f_any" to listOf("Любой", "Будь-який", "Any"),
        "f_weight" to listOf("Минимальный вес", "Мінімальна вага", "Minimum weight"),
        "f_length" to listOf("Длительность", "Тривалість", "Duration"),
        "f_l_short" to listOf("До 24 ч", "До 24 год", "Up to 24h"),
        "f_l_mid" to listOf("24–48 ч", "24–48 год", "24–48h"),
        "f_l_long" to listOf("Больше 48 ч", "Понад 48 год", "Over 48h"),
        "f_access" to listOf("Участие", "Участь", "Access"),
        "f_a_open" to listOf("Открытые", "Відкриті", "Open"),
        "f_a_students" to listOf("Студенты и школьники", "Студенти та школярі", "Students"),
        "f_sort" to listOf("Сортировка", "Сортування", "Sort by"),
        "s_date" to listOf("По дате", "За датою", "Date"),
        "s_weight" to listOf("По весу", "За вагою", "Weight"),
        "s_teams" to listOf("По числу команд", "За кількістю команд", "Teams"),
        "f_reset" to listOf("Сбросить", "Скинути", "Reset"),
        "f_apply" to listOf("Показать: %d", "Показати: %d", "Show %d"),

        "a_fav_add" to listOf("В избранное", "До обраного", "Save"),
        "a_fav_remove" to listOf("Убрать из избранного", "Прибрати з обраного", "Remove from saved"),
        "a_share" to listOf("Поделиться", "Поділитися", "Share"),
        "a_copy" to listOf("Скопировать ссылку", "Скопіювати посилання", "Copy link"),
        "a_hide" to listOf("Скрыть", "Приховати", "Hide"),
        "copied" to listOf("Ссылка скопирована", "Посилання скопійовано", "Link copied"),
        "hidden_toast" to listOf("Скрыто. Вернуть можно в настройках", "Приховано. Повернути можна в налаштуваннях", "Hidden. Restore it in Settings"),

        "notif" to listOf("Уведомления", "Сповіщення", "Notifications"),
        "notif_on" to listOf("Напоминать об избранных", "Нагадувати про обрані", "Remind about saved events"),
        "lead_0" to listOf("За сутки до старта", "За добу до старту", "1 day before"),
        "lead_1" to listOf("За час до старта", "За годину до старту", "1 hour before"),
        "lead_2" to listOf("В момент старта", "У момент старту", "At start"),
        "n_day" to listOf("Старт через сутки", "Старт через добу", "Starts in 1 day"),
        "n_hour" to listOf("Старт через час", "Старт через годину", "Starts in 1 hour"),
        "n_start" to listOf("Начинается сейчас", "Починається зараз", "Starting now"),
        "notif_denied" to listOf(
            "Уведомления выключены. Разрешите их в настройках Android",
            "Сповіщення вимкнені. Дозвольте їх у налаштуваннях Android",
            "Notifications are off. Allow them in Android settings"
        ),
        "notif_hint" to listOf(
            "Напоминания приходят только для соревнований, отмеченных звёздочкой.",
            "Нагадування надходять лише для змагань, позначених зірочкою.",
            "Reminders only come for events you have starred."
        ),

        "hidden_sec" to listOf("Скрытые соревнования", "Приховані змагання", "Hidden events"),
        "hidden_count" to listOf("Скрыто: %d", "Приховано: %d", "Hidden: %d"),
        "restore_all" to listOf("Вернуть все", "Повернути всі", "Restore all"),

        "widget" to listOf("Виджет", "Віджет", "Widget"),
        "widget_hint" to listOf(
            "Есть три виджета: мини (2×1), обычный (4×2) и список (4×3). Они показывают избранные CTF по очереди старта, а если избранных нет, то ближайшие. Растяните виджет, чтобы видеть больше строк. Чтобы добавить: долгое нажатие на пустом месте главного экрана, затем «Виджеты» и CTF Radar.",
            "Є три віджети: міні (2×1), звичайний (4×2) і список (4×3). Вони показують обрані CTF у черзі за часом старту, а якщо обраних немає, то найближчі. Розтягніть віджет, щоб бачити більше рядків. Щоб додати: довге натискання на порожньому місці головного екрана, потім «Віджети» і CTF Radar.",
            "There are three widgets: mini (2×1), regular (4×2) and list (4×3). They show your saved CTFs in order of start time, or the nearest ones if nothing is saved. Resize a widget to see more rows. To add one, long-press an empty spot on the home screen, then Widgets and CTF Radar."
        ),
        "w_more" to listOf("+ ещё %d в очереди", "+ ще %d у черзі", "+ %d more in queue"),
        "w_empty" to listOf("Нет предстоящих CTF", "Немає майбутніх CTF", "No upcoming CTFs"),
        "tip" to listOf(
            "Долгое нажатие на соревнование открывает быстрые действия. Потяните список вниз, чтобы обновить.",
            "Довге натискання на змагання відкриває швидкі дії. Потягніть список донизу, щоб оновити.",
            "Long-press an event for quick actions. Pull the list down to refresh."
        ),
        "shared_from" to listOf("CTF Radar by Sen_txl", "CTF Radar by Sen_txl", "CTF Radar by Sen_txl"),
        "made_by" to listOf("Сделано", "Зроблено", "Made by"),
        "author" to listOf("Автор", "Автор", "Author"),
        "github_profile" to listOf("Профиль на GitHub", "Профіль на GitHub", "GitHub profile"),
    )
}
