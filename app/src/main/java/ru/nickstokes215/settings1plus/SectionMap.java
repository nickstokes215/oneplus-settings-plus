package ru.nickstokes215.settings1plus;

import java.util.ArrayList;
import java.util.LinkedHashMap;

/**
 * Карта внутренних экранов Настроек OnePlus Open, OxygenOS 15.
 * Слой не общий: у каждого раздела главной свой список.
 * Отступ (gap) начинает новую карточку. Разделитель (sep) — строка внутри текущей карточки.
 * cap — уже существующая подпись карточки: имя и размер шрифта, состав под ней не трогаем.
 */
public final class SectionMap {

    public static final String[] SECTIONS = {
            "wifi", "bluetooth", "share", "location", "display", "sound", "system", "notify", "ntf_more", "homescreen", "fold",
            "battery", "bat_level", "bat_save", "developer", "wallpaper", "wall_aod"
    };

    public static final class Item {
        public final String id;
        public final String title;
        /** row — обычный пункт, header — подпись над карточкой, block — живой или особый блок. */
        public final String kind;

        public Item(String id, String title, String kind) {
            this.id = id;
            this.title = title;
            this.kind = kind;
        }
    }

    private static final LinkedHashMap<String, Item[]> MAP = new LinkedHashMap<>();
    /** Токен brk — граница карточки на экране телефона. Не путать с отступом, который создаёт пользователь. */
    private static final LinkedHashMap<String, String[]> LAYOUT = new LinkedHashMap<>();

    static {
        MAP.put("wifi", new Item[] {
                row("wifi_main", "Wi-Fi"),
                row("wifi_assist", "Помощник по Wi-Fi")
        });
        MAP.put("bluetooth", new Item[] {
                row("bt_main", "Bluetooth"),
                row("bt_name", "Имя устройства")
        });
        MAP.put("mobile", new Item[] {
                row("mobile_calls", "Вызов"),
                row("mobile_inet", "Интернет"),
                row("mobile_auto", "Автоматически переключать SIM-карту для мобильных данных"),
                row("mobile_incall", "Использовать мобильные данные во время вызовов"),
                row("mobile_data", "Мобильные данные"),
                row("mobile_usage", "Трафик данных"),
                row("mobile_esim", "eSIM-карта"),
                row("mobile_beacon", "BeaconLink"),
                row("mobile_roam", "ORoaming")
        });
        MAP.put("share", new Item[] {
                row("share_hotspot", "Персональная точка доступа"),
                row("share_vpn", "VPN"),
                row("share_nfc", "NFC"),
                row("share_dns", "Частный DNS-сервер"),
                row("share_multi", "Multi-Screen Connect"),
                row("share_iphone", "iPhone или компьютер"),
                row("share_windows", "Связь с Windows"),
                row("share_cast", "Трансляция экрана"),
                row("share_sensor", "Сенсорное взаимодействие"),
                row("share_quick", "Быстрое подключение")
        });
        MAP.put("location", new Item[] {
                row("loc_main", "Включить геолокацию"),
                header("loc_manage", "Управление геолокацией"),
                row("loc_scan", "Поиск сетей Wi-Fi и устройств Bluetooth"),
                row("loc_safe", "Безопасные места"),
                row("loc_quake", "Оповещения о землетрясениях"),
                row("loc_share", "Передача геоданных Google"),
                row("loc_precise", "Точная геолокация"),
                row("loc_timeline", "Хронология"),
                row("loc_emergency", "Экстренные оповещения")
        });
        MAP.put("display", new Item[] {
                row("disp_light", "Светлый режим"),
                row("disp_dark_card", "Режим затемнения"),
                row("disp_schedule", "Запланировано"),
                row("disp_dark", "Настройки режима затемнения"),
                header("disp_bright_h", "Яркость"),
                row("disp_auto", "Авторегулировка яркости"),
                row("disp_color", "Цветовой режим экрана"),
                row("disp_eye", "Защита глаз и сон"),
                row("disp_tone", "Адаптивные оттенки"),
                row("disp_font", "Шрифт"),
                row("disp_scale", "Масштаб отображения"),
                header("disp_o1", "O1 Ultra Vision Engine"),
                row("disp_sharp", "Повышение резкости изображения"),
                row("disp_video", "Улучшение цветопередачи в видео"),
                row("disp_rotate", "Автоповорот"),
                row("disp_timeout", "Автовыключение экрана"),
                row("disp_attention", "Внимание к экрану"),
                row("disp_hz", "Частота обновления экрана"),
                row("disp_full", "Полноэкранный режим для приложений")
        });
        MAP.put("sound", new Item[] {
                row("snd_captions", "Автоматические субтитры"),
                row("snd_vib_ring", "Вибрация при звонке"),
                row("snd_vib_level", "Интенсивность вибрации"),
                row("snd_mute_media", "Выключить звук мультимедиа в режиме без звука"),
                row("snd_dnd", "Не беспокоить"),
                header("snd_vol", "Громкость"),
                row("snd_key", "Функция кнопки громкости"),
                row("snd_app_vol", "Громкость звука отдельных приложений"),
                header("snd_ring", "Рингтон и звуки оповещений"),
                row("snd_ringtone", "Мелодия звонка"),
                row("snd_notify", "Сигнал уведомления"),
                row("snd_more_sounds", "Другие звуки"),
                header("snd_fx", "Звуковые эффекты"),
                row("snd_fx_set", "Настройки звуковых эффектов"),
                header("snd_haptic_h", "Сенсорный отклик"),
                row("snd_haptic", "Сенсорный отклик"),
                row("snd_more", "Больше")
        });
        MAP.put("system", new Item[] {
                row("sys_update", "Обновление программного обеспечения"),
                row("sys_stylus", "Стилус"),
                row("sys_nav", "Навигация в системе"),
                row("sys_lang", "Язык и регион"),
                row("sys_applang", "Языки приложений"),
                row("sys_keyboard", "Клавиатура и способ ввода"),
                row("sys_time", "Дата и время"),
                row("sys_backup", "Резервное копирование и сброс"),
                row("sys_repair", "Режим ремонта"),
                row("sys_dev", "Возможности разработчика"),
                row("sys_recommend", "Рекомендуемые сервисы")
        });
        MAP.put("notify", new Item[] {
                row("ntf_status", "Строка состояния"),
                row("ntf_quick", "Быстрые настройки"),
                row("ntf_live", "Живые оповещения"),
                row("ntf_food", "Оповещения приложений"),
                header("ntf_place", "По местоположению"),
                row("ntf_lock", "Скрывать данные уведомлений на экране блокировки"),
                row("ntf_wake", "Включать экран при получении уведомлений"),
                row("ntf_other", "Другие настройки уведомлений")
        });
        MAP.put("ntf_more", new Item[] {
                row("ntfm_traffic", "Отображать расход трафика данных в быстрых настройках"),
                row("ntfm_mute", "Приглушить уведомления"),
                row("ntfm_bubble", "Bubble-уведомления"),
                row("ntfm_silent", "Скрыть беззвучные уведомления из строки состояния"),
                row("ntfm_enhanced", "Расширенные уведомления"),
                row("ntfm_weather", "Погода и время"),
                row("ntfm_smart", "Умная защита уведомлений"),
                row("ntfm_log", "Журнал уведомлений")
        });
        MAP.put("homescreen", new Item[] {
                header("hs_home", "Главный экран"),
                row("hs_layout", "Главный экран"),
                row("hs_gesture", "Жест извлечения панели значков"),
                row("hs_lock_layout", "Заблокировать макет"),
                row("hs_autofill", "Автозаполнение значков"),
                row("hs_double", "Дважды коснитесь для блокировки"),
                row("hs_swipe", "Смахнуть вниз на главном экране"),
                row("hs_extra", "Дополнительный материал"),
                row("hs_anim", "Эффект анимации"),
                header("hs_lock", "Экран блокировки"),
                row("hs_lift", "Поднять для активации"),
                row("hs_dt", "Включение и выключение экрана двойным касанием"),
                row("hs_media", "Показать проигрыватель мультимедиа"),
                row("hs_shortcuts", "Ярлыки на экране блокировки"),
                row("hs_pocket", "Защита от случайных нажатий в кармане"),
                row("hs_sign", "Подпись на экране блокировки"),
                header("hs_recent", "Недавние задачи"),
                row("hs_recents", "Управление приложениями")
        });
        MAP.put("fold", new Item[] {
                row("fold_scale", "Масштаб отображения"),
                row("fold_dual", "Двухоконный режим"),
                row("fold_tasks", "Панель задач"),
                row("fold_switch", "Переключение экранов")
        });
        MAP.put("battery", new Item[] {
                row("bat_mode", "Режим работы от батареи"),
                row("bat_level", "Уровень заряда батареи"),
                row("bat_save", "Настройки энергосбережения"),
                header("bat_usage", "Расход заряда батареи"),
                row("bat_apps", "Расход заряда батареи приложениями")
        });
        MAP.put("bat_level", new Item[] {
                row("batlv_max", "Максимальная ёмкость"),
                row("batlv_smart", "Умная зарядка"),
                row("batlv_limit", "Индивидуальный лимит зарядки")
        });
        MAP.put("bat_save", new Item[] {
                header("bats_head", "Энергосбережение"),
                row("bats_exit", "Автоматический выход из режима энергосбережения"),
                row("bats_enter", "Автоматический вход в режим энергосбережения"),
                header("bats_other", "Другие"),
                row("bats_sleep", "Оптимизация на время сна"),
                row("bats_video", "Экономия энергии при просмотре видео"),
                row("bats_apps", "Управление расходом заряда батареи приложениями")
        });
        MAP.put("developer", new Item[] {
                row("dev_untrusted", "Приложения от непроверенных разработчиков"),
                row("dev_on", "Возможности разработчика"),
                header("dev_mem_h", "Память"),
                row("dev_mem", "Память"),
                row("dev_bug", "Отчет об ошибке"),
                row("dev_backup_pw", "Пароль для резервного копирования"),
                row("dev_no_lock", "Не использовать экран блокировки"),
                row("dev_stay", "Не выключать экран при зарядке"),
                row("dev_btsnoop", "Включить snoop-логи Bluetooth HCI"),
                row("dev_oem", "Заводская разблокировка"),
                row("dev_running", "Работающие службы"),
                row("dev_webview", "Сервис WebView"),
                row("dev_qs", "Элементы в быстрых настройках"),
                header("dev_dbg_h", "Отладка"),
                row("dev_overlay", "Разрешить экранный оверлей в настройках"),
                row("dev_modem", "Разрешить имитацию модема"),
                row("dev_usb", "Отладка по USB"),
                row("dev_usb_revoke", "Отозвать доступ для отладки по USB"),
                row("dev_wifi_adb", "Отладка по Wi-Fi"),
                row("dev_adb_timeout", "Отключить автоматический отзыв авторизации adb"),
                row("dev_attr", "Включить проверку атрибутов"),
                row("dev_debug_app", "Выбрать приложение для отладки"),
                row("dev_wait", "Ждать подключения отладчика"),
                row("dev_verify", "Проверять приложения при установке"),
                row("dev_bytecode", "Проверять байт-код приложений, доступных для отладки"),
                row("dev_logbuf", "Размер буфера журнала"),
                row("dev_experimental", "Экспериментальные функции"),
                row("dev_gpu", "Отладка графического процессора"),
                row("dev_angle", "Включить ANGLE (экспериментальная функция)?"),
                row("dev_driver", "Настройки графического драйвера"),
                row("dev_driver_change", "Изменение настроек графического драйвера"),
                row("dev_compat", "Изменение настроек совместимости приложений"),
                row("dev_refresh", "Частота обновления"),
                row("dev_peak", "Тест пиковой яркости"),
                header("dev_net_h", "Сети"),
                row("dev_down", "Ограничение скорости скачивания"),
                row("dev_5g", "Режим сети 5G"),
                row("dev_ringtone_video", "Рингтоны из видео"),
                row("dev_wfd", "Серт. беспроводн. мониторов"),
                row("dev_wifi_log", "Подробный журнал Wi-Fi"),
                row("dev_wifi_scan", "Ограничивать поиск сетей Wi-Fi"),
                row("dev_mac", "Случайный MAC-адреса в сети Wi-Fi"),
                row("dev_mobile_on", "Не отключать мобильный интернет"),
                row("dev_tether_hw", "Аппаратное ускорение в режиме модема"),
                row("dev_usb_default", "Конфигурация USB по умолчанию"),
                row("dev_usb_cfg", "Конфигурация USB"),
                row("dev_bt_noname", "Показывать Bluetooth-устройства без названий"),
                row("dev_le_offload", "Отключить аппаратную разгрузку Bluetooth LE Audio"),
                row("dev_avrcp", "Версия Bluetooth AVRCP"),
                row("dev_map", "Версия Bluetooth MAP"),
                row("dev_bt_max", "Максимальное количество подключенных Bluetooth-аудиоустройств"),
                row("dev_hd", "HD Audio"),
                row("dev_bt_bits", "Бит на выборку аудио Bluetooth"),
                row("dev_bt_channel", "Режим аудиоканала Bluetooth"),
                row("dev_bt_codec", "Аудиокодек Bluetooth"),
                row("dev_ldac", "Аудиокодек LDAC для Bluetooth: качество воспроизведения"),
                row("dev_lhdc", "Кодек LHDC: качество передачи аудио"),
                row("dev_bt_rate", "Частота дискретизации аудио Bluetooth"),
                row("dev_nfc_log", "Подробный журнал отладки NFC"),
                row("dev_nfc_nci", "Журнал NFC NCI без фильтрации"),
                header("dev_in_h", "Ввод"),
                row("dev_touch", "Показать касания"),
                row("dev_pointer_loc", "Место касания"),
                header("dev_draw_h", "Отрисовка"),
                row("dev_surface", "Показ. обнов. поверхности"),
                row("dev_bounds", "Показать границы элементов"),
                row("dev_rtl", "Принудить интерфейс"),
                row("dev_anim_win", "Анимация окон"),
                row("dev_anim_trans", "Анимация переходов"),
                row("dev_anim_dur", "Длительность анимации"),
                row("dev_secondary", "Эмуляция доп. экранов"),
                row("dev_density", "Минимальная ширина"),
                row("dev_cutout", "Вырез на экране"),
                row("dev_nav", "Прозрачная панель навигации"),
                header("dev_hw_h", "Аппаратное ускорение отрисовки"),
                row("dev_hw_updates", "Показывать обнов. экрана"),
                row("dev_hw_layers", "Показ. аппаратные обновл."),
                row("dev_overdraw_sys", "Отладка наложения"),
                row("dev_clip", "Отладка операций усечения сложной формы"),
                row("dev_force_dark", "Переопределение включения тёмной темы"),
                row("dev_blur", "Размытие на уровне окон"),
                row("dev_msaa_sys", "Включить 4x MSAA"),
                row("dev_hw_overlay", "Откл. аппарат. наложения"),
                row("dev_simulate", "Имитировать аномалию"),
                header("dev_media_h", "Мультимедиа"),
                row("dev_usb_audio", "Откл. передачу аудио (USB)"),
                row("dev_transcode", "Настройки перекодирования медиафайлов"),
                row("dev_drm", "Настройки DRM для медиаконтента"),
                header("dev_mon_h", "Мониторинг"),
                row("dev_strict", "Строгий режим"),
                row("dev_gpu_prof", "GPU-рендеринг профиля"),
                header("dev_app_h", "Приложения"),
                row("dev_kill", "Вытеснение фоновых Activity"),
                row("dev_bg_limit", "Лимит фоновых процессов"),
                row("dev_bg_check", "Фоновая проверка"),
                row("dev_crash", "Всегда показывать сообщение об ошибке"),
                row("dev_anr", "ANR в фоновом режиме"),
                row("dev_cached", "Приостановить работу кешированных приложений"),
                row("dev_channel", "Показывать предупреждения канала передачи уведомлений"),
                row("dev_demo", "Отключить защиту при демонстрации экрана"),
                row("dev_importance", "Сбросить настройки важности"),
                row("dev_disabled", "Отключенные приложения"),
                row("dev_ext", "Разрешить сохранение на внешние накопители"),
                row("dev_resize", "Изменение размера в многооконном режиме"),
                row("dev_freeform", "Разрешить создание окон произвольной формы"),
                row("dev_desktop", "Принудительное включение режима рабочего стола"),
                row("dev_fixed_scale", "Включить неизменяемый масштаб в многооконном режиме"),
                row("dev_back_anim", "Анимации подсказки для жеста \"Назад\""),
                row("dev_shortcut", "Сброс счетчиков ShortcutManager"),
                row("dev_child", "Отключить ограничения для дочерних процессов"),
                row("dev_perm", "Отключить контроль разрешений"),
                header("dev_fill_h", "Автозаполнение"),
                row("dev_fill_log", "Журнал"),
                row("dev_fill_limit", "Лимит запросов на сеанс"),
                row("dev_fill_max", "Максимальное количество видимых наборов данных"),
                row("dev_fill_reset", "Восстановить значения по умолчанию"),
                header("dev_store_h", "Хранилище"),
                row("dev_shared", "Общие данные"),
                header("dev_loc_h", "Местоположение"),
                row("dev_mock", "Выбрать приложение для фиктивных местоположений"),
                row("dev_gnss", "Полные измерения GNSS"),
                header("dev_ime_h", "Способ ввода"),
                row("dev_stylus", "Рукописный ввод стилусом")
        });
        MAP.put("wallpaper", new Item[] {
                header("wall_theme_h", "Темы"),
                row("wall_current", "Текущая тема"),
                row("wall_mine", "Мои темы"),
                row("wall_other", "Другие темы"),
                row("wall_paper", "Обои"),
                row("wall_aod", "Всегда включенный дисплей"),
                row("wall_font", "Шрифт"),
                row("wall_icons", "Значки"),
                row("wall_colors", "Цвета"),
                row("wall_edge", "Световой сигнал на кромке")
        });
        MAP.put("wall_aod", new Item[] {
                row("aodh_main", "Всегда включенный дисплей"),
                row("aodh_smooth", "Плавный"),
                row("aodh_classic", "Классика"),
                row("aodh_show", "Настройки отображения"),
                row("aodh_info", "Информация"),
                row("aodh_context", "Контекстная информация"),
                row("aodh_new", "Новые уведомления"),
                row("aodh_power", "Энергосбережение")
        });
        // brk — граница без своего имени. cap — подпись карточки, её можно переименовать. dyn — живой кусок без своей подписи.
        LAYOUT.put("wifi", new String[] {
                "wifi_main", "wifi_assist", "cap:wifi_saved", "cap:wifi_avail"
        });
        LAYOUT.put("bluetooth", new String[] {
                "bt_main", "bt_name", "cap:bt_paired", "cap:bt_avail"
        });
        LAYOUT.put("mobile", new String[] {
                "dyn:mobile_sims", "brk",
                "mobile_calls", "mobile_inet", "mobile_auto", "mobile_incall", "brk",
                "mobile_data", "mobile_usage", "brk",
                "mobile_esim", "mobile_beacon", "mobile_roam", "brk",
                "dyn:mobile_seek"
        });
        LAYOUT.put("share", new String[] {
                "share_hotspot", "brk",
                "share_vpn", "share_nfc", "share_dns", "brk",
                "share_multi", "share_iphone", "share_windows", "share_cast", "share_sensor", "share_quick"
        });
        LAYOUT.put("location", new String[] {
                "loc_main", "cap:loc_manage", "loc_scan", "cap:loc_recent", "brk",
                "loc_safe", "loc_quake", "loc_share", "loc_precise", "loc_timeline", "loc_emergency"
        });
        LAYOUT.put("display", new String[] {
                "disp_light", "disp_dark_card", "disp_schedule", "disp_dark", "cap:disp_bright_h",
                "dyn:disp_slider", "disp_auto", "brk",
                "disp_color", "disp_eye", "disp_tone", "brk",
                "disp_font", "disp_scale", "brk",
                "cap:disp_o1", "disp_sharp", "disp_video", "brk",
                "disp_rotate", "disp_timeout", "disp_attention", "disp_hz", "disp_full", "brk",
                "dyn:disp_seek"
        });
        LAYOUT.put("sound", new String[] {
                "snd_captions", "brk",
                "snd_vib_ring", "snd_vib_level", "snd_mute_media", "snd_dnd", "cap:snd_vol",
                "dyn:snd_sliders", "brk",
                "snd_key", "brk",
                "snd_app_vol", "brk",
                "cap:snd_ring", "snd_ringtone", "snd_notify", "snd_more_sounds", "brk",
                "cap:snd_fx", "snd_fx_set", "brk",
                "cap:snd_haptic_h", "snd_haptic", "brk",
                "snd_more", "brk",
                "dyn:snd_seek"
        });
        LAYOUT.put("system", new String[] {
                "sys_update", "brk",
                "sys_stylus", "sys_nav", "sys_lang", "sys_applang", "sys_keyboard", "sys_time", "brk",
                "sys_backup", "brk",
                "sys_repair", "sys_dev", "sys_recommend", "brk",
                "dyn:sys_seek"
        });
        LAYOUT.put("notify", new String[] {
                "ntf_status", "ntf_quick", "ntf_live", "ntf_food", "brk",
                "cap:ntf_place", "brk",
                "ntf_lock", "ntf_wake", "ntf_other", "brk",
                "dyn:ntf_apps"
        });
        LAYOUT.put("ntf_more", new String[] {
                "ntfm_traffic", "brk",
                "ntfm_mute", "ntfm_bubble", "ntfm_silent", "ntfm_enhanced", "ntfm_weather", "ntfm_smart", "ntfm_log"
        });
        LAYOUT.put("homescreen", new String[] {
                "cap:hs_home", "hs_layout", "hs_gesture", "hs_lock_layout", "hs_autofill",
                "hs_double", "hs_swipe", "hs_extra", "hs_anim", "brk",
                "cap:hs_lock", "hs_lift", "hs_dt", "hs_media", "hs_shortcuts", "hs_pocket", "hs_sign", "brk",
                "cap:hs_recent", "hs_recents", "brk",
                "dyn:hs_seek"
        });
        LAYOUT.put("fold", new String[] {
                "fold_scale", "fold_dual", "fold_tasks", "brk",
                "fold_switch", "brk",
                "dyn:fold_seek"
        });
        LAYOUT.put("battery", new String[] {
                "dyn:bat_meter",
                "bat_mode", "brk",
                "bat_level", "bat_save", "brk",
                "cap:bat_usage",
                "dyn:bat_chart",
                "bat_apps",
                "dyn:bat_applist"
        });
        LAYOUT.put("bat_level", new String[] {
                "batlv_max",
                "dyn:batlv_note",
                "batlv_smart", "brk",
                "batlv_limit",
                "dyn:batlv_limit_note"
        });
        LAYOUT.put("bat_save", new String[] {
                "cap:bats_head",
                "bats_exit", "bats_enter", "brk",
                "cap:bats_other",
                "bats_sleep", "brk",
                "bats_video", "brk",
                "bats_apps"
        });
        LAYOUT.put("developer", new String[] {
                "dev_untrusted", "dev_on", "brk",
                "cap:dev_mem_h", "dev_mem", "brk",
                "dev_bug", "dev_backup_pw", "dev_no_lock", "dev_stay", "dev_btsnoop", "dev_oem",
                "dev_running", "dev_webview", "dev_qs", "brk",
                "cap:dev_dbg_h",
                "dev_overlay", "dev_modem", "dev_usb", "dev_usb_revoke", "dev_wifi_adb", "dev_adb_timeout",
                "dev_attr", "dev_debug_app", "dev_wait", "dev_verify", "dev_bytecode", "dev_logbuf",
                "dev_experimental", "dev_gpu", "dev_angle", "dev_driver", "dev_driver_change", "dev_compat",
                "dev_refresh", "dev_peak", "brk",
                "cap:dev_net_h",
                "dev_down", "dev_5g", "dev_ringtone_video", "dev_wfd", "dev_wifi_log", "dev_wifi_scan",
                "dev_mac", "dev_mobile_on", "dev_tether_hw", "dev_usb_default", "dev_usb_cfg", "dev_bt_noname",
                "dev_le_offload", "dev_avrcp", "dev_map", "dev_bt_max", "dev_hd", "dev_bt_bits", "dev_bt_channel",
                "dev_bt_codec", "dev_ldac", "dev_lhdc", "dev_bt_rate", "dev_nfc_log", "dev_nfc_nci", "brk",
                "cap:dev_in_h", "dev_touch", "dev_pointer_loc", "brk",
                "cap:dev_draw_h",
                "dev_surface", "dev_bounds", "dev_rtl", "dev_anim_win", "dev_anim_trans", "dev_anim_dur",
                "dev_secondary", "dev_density", "dev_cutout", "dev_nav", "brk",
                "cap:dev_hw_h",
                "dev_hw_updates", "dev_hw_layers", "dev_overdraw_sys", "dev_clip", "dev_force_dark", "dev_blur",
                "dev_msaa_sys", "dev_hw_overlay", "dev_simulate", "brk",
                "cap:dev_media_h", "dev_usb_audio", "dev_transcode", "dev_drm", "brk",
                "cap:dev_mon_h", "dev_strict", "dev_gpu_prof", "brk",
                "cap:dev_app_h",
                "dev_kill", "dev_bg_limit", "dev_bg_check", "dev_crash", "dev_anr", "dev_cached", "dev_channel",
                "dev_demo", "dev_importance", "dev_disabled", "dev_ext", "dev_resize", "dev_freeform",
                "dev_desktop", "dev_fixed_scale", "dev_back_anim", "dev_shortcut", "dev_child", "dev_perm", "brk",
                "cap:dev_fill_h", "dev_fill_log", "dev_fill_limit", "dev_fill_max", "dev_fill_reset", "brk",
                "cap:dev_store_h", "dev_shared", "brk",
                "cap:dev_loc_h", "dev_mock", "dev_gnss", "brk",
                "cap:dev_ime_h", "dev_stylus"
        });
        LAYOUT.put("wallpaper", new String[] {
                "cap:wall_theme_h", "wall_current", "wall_mine", "wall_other", "brk",
                "wall_paper", "wall_aod", "wall_font", "wall_icons", "brk",
                "wall_colors", "wall_edge"
        });
        LAYOUT.put("wall_aod", new String[] {
                "aodh_main", "brk",
                "aodh_smooth", "aodh_classic", "aodh_show", "brk",
                "aodh_info", "aodh_context", "aodh_new", "aodh_power"
        });
    }

    private SectionMap() {
    }

    public static boolean has(String section) {
        // «Мобильная сеть» на главной остаётся пунктом. Внутрь раздела модуль больше не заходит.
        if (section == null || "mobile".equals(section) || "developer".equals(section)
                || "wallpaper".equals(section) || "wall_aod".equals(section)) {
            return false;
        }
        return MAP.containsKey(section);
    }

    public static Item[] items(String section) {
        Item[] items = MAP.get(section);
        return items == null ? new Item[0] : items;
    }

    public static Item item(String section, String id) {
        Item[] items = items(section);
        for (int i = 0; i < items.length; i++) {
            if (items[i].id.equals(id)) {
                return items[i];
            }
        }
        return null;
    }

    /** Заголовок строки принадлежит карте этого раздела. */
    public static boolean ownsTitle(String section, String title) {
        String key = HomeOrder.norm(title);
        if (key.length() == 0) {
            return false;
        }
        Item[] rows = items(section);
        for (int i = 0; i < rows.length; i++) {
            if (HomeOrder.norm(rows[i].title).equals(key)) {
                return true;
            }
            String forced = forcedTitle(rows[i].id);
            if (forced.length() > 0 && HomeOrder.norm(forced).equals(key)) {
                return true;
            }
        }
        return false;
    }

    public static String screenTitle(String section) {
        if ("ntf_more".equals(section)) {
            return "Другие настройки уведомлений";
        }
        if ("bat_level".equals(section)) {
            return "Уровень заряда батареи";
        }
        if ("bat_save".equals(section)) {
            return "Настройки энергосбережения";
        }
        if ("wallpaper".equals(section)) {
            return "Обои и стили";
        }
        if ("wall_aod".equals(section)) {
            return "Всегда включенный дисплей";
        }
        return HomeOrder.titleOf(section);
    }

    /** Короткий состав: только скрытие и имя, без отступов, разделителей и своих приложений. */
    public static boolean plain(String section) {
        return "ntf_more".equals(section);
    }

    /** Подзаголовок в слое не показываем и не объясняем. */
    public static boolean bare(String id) {
        return id != null && (id.startsWith("ntf_") || id.startsWith("ntfm_"));
    }

    public static ArrayList<String> defaultLayout(String section) {
        ArrayList<String> rows = new ArrayList<>();
        String[] spec = LAYOUT.get(section);
        if (spec != null) {
            for (int i = 0; i < spec.length; i++) {
                rows.add(spec[i]);
            }
            return rows;
        }
        Item[] items = items(section);
        for (int i = 0; i < items.length; i++) {
            rows.add(items[i].id);
        }
        return rows;
    }

    public static boolean isBrk(String token) {
        return "brk".equals(token);
    }

    /** Живой блок. В слое только пояснение, хук его не переписывает. */
    public static boolean isDyn(String token) {
        return token != null && token.startsWith("dyn:");
    }

    public static String dynText(String token) {
        if (!isDyn(token)) {
            return "";
        }
        String id = token.substring(4);
        if ("wifi_saved".equals(id)) {
            return "Сохранённые сети. Список постоянно обновляется, точного перечня здесь не будет.";
        }
        if ("wifi_avail".equals(id)) {
            return "Доступные сети и кнопка «Обновить». Список живой, его не трогаем.";
        }
        if ("bt_paired".equals(id)) {
            return "Сопряжённые устройства. Список живой.";
        }
        if ("bt_avail".equals(id)) {
            return "Доступные устройства рядом. Список живой.";
        }
        if ("mobile_sims".equals(id)) {
            return "Карточки SIM. Операторы и номера остаются системными.";
        }
        if ("mobile_seek".equals(id) || "disp_seek".equals(id) || "snd_seek".equals(id) || "sys_seek".equals(id)) {
            return "Дальше карточка «Возможно, вы ищете». Пункты внутри плавают, в модуль не входят.";
        }
        if ("loc_recent".equals(id)) {
            return "Недавние запросы местоположения. Приложения в списке живые, поимённо не трогаем.";
        }
        if ("disp_slider".equals(id)) {
            return "Ползунок яркости. Уровень системный, его не переписываем.";
        }
        if ("snd_sliders".equals(id)) {
            return "Ползунки громкости: мультимедиа, рингтон, уведомление, будильник. Уровни не трогаем.";
        }
        if ("ntf_apps".equals(id)) {
            return "Уведомления приложений. Список недавних живой, приложения поимённо не входят.";
        }
        if ("hs_seek".equals(id) || "fold_seek".equals(id)) {
            return "Дальше карточка «Возможно, вы ищете». Подпись и всё, что под ней, живое. Карта на этом кончается.";
        }
        if ("bat_meter".equals(id)) {
            return "Процент, время работы и полоска заряда. Цифры живые, их не переписываем.";
        }
        if ("bat_chart".equals(id)) {
            return "График и минуты с последней зарядки. Картинка живая.";
        }
        if ("bat_applist".equals(id)) {
            return "Список приложений под расходом. Состав живой, поимённо не входит.";
        }
        if ("batlv_note".equals(id)) {
            return "Абзац про максимальную ёмкость. Текст системный.";
        }
        if ("batlv_limit_note".equals(id)) {
            return "Абзац под лимитом зарядки. Текст системный.";
        }
        return "Динамический блок. На телефоне его не меняем.";
    }

    /** Старые id из 1.03, которые больше не пункты. null — выкинуть из списка. */
    public static String legacy(String id) {
        if (id == null || id.length() == 0) {
            return null;
        }
        if (id.endsWith("_maybe") || id.indexOf("_seek_") >= 0) {
            return null;
        }
        if ("disp_theme".equals(id)) {
            return "disp_light";
        }
        if ("wifi_saved".equals(id) || "dyn:wifi_saved".equals(id)) {
            return "cap:wifi_saved";
        }
        if ("wifi_avail".equals(id) || "dyn:wifi_avail".equals(id)) {
            return "cap:wifi_avail";
        }
        if ("bt_paired".equals(id) || "dyn:bt_paired".equals(id)) {
            return "cap:bt_paired";
        }
        if ("bt_avail".equals(id) || "dyn:bt_avail".equals(id)) {
            return "cap:bt_avail";
        }
        if ("loc_recent".equals(id) || "dyn:loc_recent".equals(id)) {
            return "cap:loc_recent";
        }
        if ("loc_manage".equals(id) || "disp_bright_h".equals(id) || "disp_o1".equals(id)
                || "snd_vol".equals(id) || "snd_ring".equals(id) || "snd_fx".equals(id)
                || "snd_haptic_h".equals(id)) {
            return "cap:" + id;
        }
        if ("mobile_sims".equals(id)) {
            return "dyn:mobile_sims";
        }
        if ("disp_slider".equals(id)) {
            return "dyn:disp_slider";
        }
        if ("snd_sliders".equals(id)) {
            return "dyn:snd_sliders";
        }
        return id;
    }

    /** Подпись уже существующей карточки. Хук меняет имя и размер, детей не переписывает. */
    public static boolean isCap(String token) {
        return token != null && token.startsWith("cap:") && token.length() > 4;
    }

    public static String capId(String token) {
        if (!isCap(token)) {
            return "";
        }
        String rest = token.substring(4);
        int cut = rest.indexOf(':');
        return cut < 0 ? rest : rest.substring(0, cut);
    }

    public static String capDefaultTitle(String id) {
        if ("wifi_saved".equals(id)) {
            return "Сохранённые сети";
        }
        if ("wifi_avail".equals(id)) {
            return "Доступные сети";
        }
        if ("bt_paired".equals(id)) {
            return "Сопряжённые устройства";
        }
        if ("bt_avail".equals(id)) {
            return "Доступные устройства";
        }
        if ("loc_recent".equals(id)) {
            return "Недавние запросы местоположения";
        }
        for (int i = 0; i < SECTIONS.length; i++) {
            Item item = item(SECTIONS[i], id);
            if (item != null) {
                return item.title;
            }
        }
        return "";
    }

    public static String capNote(String id) {
        if ("wifi_saved".equals(id)) {
            return "Список под этой подписью постоянно обновляется. Состав сетей здесь не задаётся.";
        }
        if ("wifi_avail".equals(id)) {
            return "Доступные сети и кнопка «Обновить» остаются живыми.";
        }
        if ("bt_paired".equals(id)) {
            return "Список сопряжённых устройств живой, поимённо не меняется.";
        }
        if ("bt_avail".equals(id)) {
            return "Устройства рядом — живой список, его не переписываем.";
        }
        if ("loc_recent".equals(id)) {
            return "Приложения в списке живые, поимённо не меняются.";
        }
        if ("disp_bright_h".equals(id)) {
            return "Подпись над ползунком яркости. Сам ползунок системный.";
        }
        if ("snd_vol".equals(id)) {
            return "Подпись над ползунками громкости. Уровни не трогаем.";
        }
        if ("ntf_place".equals(id)) {
            return "Три карточки: экран блокировки, уведомление, значки. Скрыть убирает весь блок.";
        }
        if ("hs_home".equals(id) || "hs_lock".equals(id) || "hs_recent".equals(id)) {
            return "Подпись карточки. Строки под ней переименовываются и прячутся отдельно.";
        }
        return "Название карточки на экране телефона. Пункты под ним остаются системными.";
    }

    public static boolean isSep(String token) {
        return token != null && (token.equals("sep") || token.startsWith("sep:"));
    }

    public static String sepTitle(String token) {
        if (token == null || !token.startsWith("sep:")) {
            return "";
        }
        return decode(token.substring(4));
    }

    public static String sepToken(String title) {
        if (title == null) {
            title = "";
        }
        title = title.replace('\n', ' ').trim();
        if (title.length() == 0) {
            return "sep";
        }
        try {
            return "sep:" + java.net.URLEncoder.encode(title, "UTF-8");
        } catch (Throwable t) {
            return "sep";
        }
    }

    public static String layoutKey(String section) {
        return "sec_layout_" + section;
    }

    public static String customKey(String section) {
        return "sec_custom_" + section;
    }

    public static String appsKey(String section) {
        return "sec_apps_" + section;
    }

    public static String titleKey(String section, String id) {
        return "sec_title_" + section + "_" + id;
    }

    public static String summaryKey(String section, String id) {
        return "sec_sum_" + section + "_" + id;
    }

    public static String hideKey(String section, String id) {
        return "sec_hide_" + section + "_" + id;
    }

    /** Размер шрифта подписи карточки. Пусто — системный размер не трогаем. Диапазон 11–28, как на главной. */
    public static String sizeKey(String section, String id) {
        return "sec_size_" + section + "_" + id;
    }

    /** Короткие имена двух карточек темы. Пусто — системный заголовок не подменяется. */
    public static String forcedTitle(String id) {
        if ("disp_light".equals(id)) {
            return "Светлая тема";
        }
        if ("disp_dark_card".equals(id)) {
            return "Тёмная тема";
        }
        if ("ntfm_bubble".equals(id)) {
            return "Плавающие уведомления";
        }
        return "";
    }

    /** Имя на телефоне своё, в модуле поле закрыто. Скрытие остаётся. */
    public static boolean lockedName(String id) {
        return "ntfm_traffic".equals(id)
                || "ntfm_mute".equals(id)
                || "ntfm_bubble".equals(id)
                || "ntfm_silent".equals(id)
                || "ntfm_enhanced".equals(id);
    }

    /** Подзаголовок не показываем: живой статус, переключатель или пункт без своей подписи. */
    public static boolean noSubtitle(String id) {
        return keepsSystemSummary(id) || isPlainToggle(id) || isFixedRow(id);
    }

    /** Подзаголовок убран по просьбе: на телефоне он не нужен. */
    public static boolean isFixedRow(String id) {
        if (bare(id)) {
            return true;
        }
        return "disp_full".equals(id)
                || (id != null && id.startsWith("dev_"))
                || "disp_light".equals(id)
                || "disp_dark_card".equals(id)
                || "disp_dark".equals(id)
                || "disp_color".equals(id)
                || "disp_eye".equals(id)
                || "disp_font".equals(id)
                || "disp_scale".equals(id)
                || "snd_captions".equals(id)
                || "snd_more_sounds".equals(id)
                || "snd_more".equals(id)
                || "loc_safe".equals(id)
                || "loc_quake".equals(id)
                || "loc_share".equals(id)
                || "loc_precise".equals(id)
                || "loc_timeline".equals(id)
                || "loc_emergency".equals(id)
                || "sys_recommend".equals(id)
                || "sys_dev".equals(id)
                || "sys_backup".equals(id)
                || "sys_time".equals(id)
                || "sys_keyboard".equals(id)
                || "sys_update".equals(id)
                || "bat_level".equals(id)
                || "bat_save".equals(id)
                || "bat_apps".equals(id)
                || "bats_video".equals(id)
                || "bats_apps".equals(id)
                || "hs_extra".equals(id)
                || "hs_shortcuts".equals(id)
                || "hs_sign".equals(id)
                || "hs_recents".equals(id);
    }

    /** Строка-переключатель. Подзаголовок на ней не задаётся. */
    public static boolean isPlainToggle(String id) {
        return "mobile_auto".equals(id)
                || "mobile_incall".equals(id)
                || "mobile_roam".equals(id)
                || "loc_main".equals(id)
                || "disp_tone".equals(id)
                || "disp_attention".equals(id)
                || "snd_vib_level".equals(id)
                || "snd_fx_set".equals(id)
                || "snd_haptic".equals(id)
                || "share_quick".equals(id)
                || "hs_autofill".equals(id)
                || "hs_lift".equals(id)
                || "hs_dt".equals(id)
                || "bats_exit".equals(id)
                || "bats_enter".equals(id);
    }

    /** Подзаголовок системный: живой статус или имя, которым управляют сами Настройки. */
    public static boolean keepsSystemSummary(String id) {
        if (id == null) {
            return false;
        }
        if ("bt_name".equals(id)) {
            return true;
        }
        return "mobile_calls".equals(id)
                || "mobile_inet".equals(id)
                || "mobile_data".equals(id)
                || "mobile_usage".equals(id)
                || "mobile_esim".equals(id)
                || "mobile_beacon".equals(id)
                || "share_hotspot".equals(id)
                || "share_vpn".equals(id)
                || "share_nfc".equals(id)
                || "share_dns".equals(id)
                || "share_windows".equals(id)
                || "share_cast".equals(id)
                || "disp_schedule".equals(id)
                || "disp_sharp".equals(id)
                || "disp_video".equals(id)
                || "disp_hz".equals(id)
                || "snd_ringtone".equals(id)
                || "snd_notify".equals(id)
                || "hs_layout".equals(id)
                || "hs_swipe".equals(id)
                || "hs_anim".equals(id)
                || "bat_mode".equals(id)
                || "batlv_max".equals(id);
    }

    /** Подсказка в пустом поле. На телефон не пишется, пока человек сам не введёт текст. */
    public static String summaryHint(String id) {
        if (id == null) {
            return "";
        }
        if ("bt_name".equals(id)) {
            return "системное имя устройства";
        }
        if ("mobile_auto".equals(id) || "mobile_incall".equals(id) || "mobile_esim".equals(id)
                || "mobile_roam".equals(id) || "loc_main".equals(id) || "disp_tone".equals(id)
                || "disp_attention".equals(id) || "snd_vib_level".equals(id) || "snd_fx_set".equals(id)
                || "snd_haptic".equals(id) || "share_quick".equals(id)) {
            return "есть системный текст, пустое поле его не трогает";
        }
        if ("snd_captions".equals(id)) {
            return "системный текст про субтитры";
        }
        if ("snd_ringtone".equals(id) || "snd_notify".equals(id)) {
            return "системное имя звука";
        }
        if ("share_windows".equals(id) || "mobile_beacon".equals(id) || "disp_schedule".equals(id)
                || "disp_sharp".equals(id) || "disp_video".equals(id)) {
            return "есть состояние, например Выкл.";
        }
        return "";
    }

    /** Короткая пометка, почему пункт не стоит дробить поимённо. */
    public static String note(String id) {
        if (id == null) {
            return "";
        }
        if ("disp_light".equals(id) || "disp_dark_card".equals(id)) {
            return "Две карточки рядом. Длинное системное имя на экране меняется на короткое. Это не яркость и не расписание.";
        }
        if ("wifi_assist".equals(id)) {
            return "Ускорение Wi-Fi: при слабой сети телефон берёт мобильный интернет. Сам Wi-Fi не выключает.";
        }
        if ("disp_sharp".equals(id)) {
            return "Резкость картинки. Не масштаб и не размер шрифта.";
        }
        if ("disp_video".equals(id)) {
            return "Улучшение видео. На обычные иконки и текст не влияет.";
        }
        if ("disp_eye".equals(id)) {
            return "Защита глаз, тёплый фильтр. Это не «Тёмная тема».";
        }
        if ("disp_tone".equals(id)) {
            return "Цветовая температура. Справа живое значение, его модуль не переписывает.";
        }
        if ("disp_attention".equals(id)) {
            return "Экран не гаснет, пока на него смотрят. Не таймаут экрана.";
        }
        if ("disp_hz".equals(id)) {
            return "Частота обновления экрана: 60, 90, 120. Не цифра в углу. Цифру ставит тумблер разработчика в модуле.";
        }
        if ("disp_full".equals(id)) {
            return "Полноэкранные жесты и область под вырезом. Не яркость.";
        }
        if ("snd_key".equals(id)) {
            return "Звук нажатий клавиатуры. Не громкость звонка.";
        }
        if ("snd_app_vol".equals(id)) {
            return "Громкость отдельных приложений. Общий ползунок остаётся.";
        }
        if ("snd_more_sounds".equals(id)) {
            return "Дополнительные системные звуки: зарядка, съёмка, клавиатура. Не мелодия звонка.";
        }
        if ("snd_dnd".equals(id)) {
            return "Не беспокоить. Это режим тишины, не ползунок громкости.";
        }
        if ("share_dns".equals(id)) {
            return "Частный DNS. Не точка доступа и не VPN.";
        }
        if ("share_multi".equals(id)) {
            return "Несколько устройств сразу. Не «Связь с Windows» и не iPhone.";
        }
        if ("share_iphone".equals(id)) {
            return "Связь с iPhone. Отдельный пункт, не Windows.";
        }
        if ("share_sensor".equals(id)) {
            return "Датчики рядом: Nearby. Не геолокация с карты.";
        }
        if ("share_quick".equals(id)) {
            return "Быстрая передача файла. Не полный шаринг экрана.";
        }
        if ("loc_safe".equals(id)) {
            return "Экстренная помощь и место для служб. Не обычная геолокация приложений.";
        }
        if ("loc_quake".equals(id)) {
            return "Предупреждение о землетрясении. На этом телефоне может быть пустым.";
        }
        if ("loc_precise".equals(id)) {
            return "Точное место вместо приблизительного. Не выключатель геолокации.";
        }
        if ("loc_timeline".equals(id)) {
            return "История перемещений. Не список приложений с доступом.";
        }
        if ("sys_stylus".equals(id)) {
            return "Стилус, если он есть. На Open без стилуса пункт может ничего не открыть.";
        }
        if ("sys_nav".equals(id)) {
            return "Жесты или кнопки навигации. Не рабочий стол.";
        }
        if ("sys_repair".equals(id)) {
            return "Диагностика и ремонт. Не сброс к заводским.";
        }
        if ("sys_recommend".equals(id)) {
            return "Рекомендации системы. Скрыть убирает блок советов, настройки не сбрасывает.";
        }
        if ("sys_dev".equals(id)) {
            return "Вход в параметры разработчика. Сами тумблеры модуля живут в карточке модуля, не здесь.";
        }
        if ("ntf_live".equals(id)) {
            return "Живые оповещения, отдельный экран. Не общая карточка уведомлений.";
        }
        if ("ntf_wake".equals(id)) {
            return "Будить экран при уведомлении. Не звук и не вибрация.";
        }
        if ("ntf_status".equals(id)) {
            return "Значки в строке состояния. Не шапка шторки и не тикер.";
        }
        if ("bats_exit".equals(id)) {
            return "Когда выходить из энергосбережения. Не вход в режим.";
        }
        if ("bats_video".equals(id)) {
            return "Видео в энергосбережении: можно не резать качество. Не яркость экрана.";
        }
        if ("batlv_smart".equals(id)) {
            return "Умная зарядка, не максимальная ёмкость. Проценты ёмкости живут в строке выше.";
        }
        if ("wall_edge".equals(id)) {
            return "Световой сигнал на кромке. Не Always on Display и не обои.";
        }
        if ("wall_aod".equals(id)) {
            return "Всегда включенный дисплей. Кнопка «Состав экрана» открывает его пункты. Карусель тем здесь не двигается.";
        }
        if ("aodh_smooth".equals(id)) {
            return "Плавный AOD, картинка на весь экран. Не классические часы.";
        }
        if ("aodh_classic".equals(id)) {
            return "Классический AOD: часы и дата. Не плавный фон.";
        }
        if ("aodh_power".equals(id)) {
            return "Энергосбережение AOD. Не общий режим батареи.";
        }
        if ("ntf_food".equals(id)) {
            return "Не строка этого экрана. Скрыть убирает на «Живых оповещениях» блок Swiggy и Zomato. Отдельной персонализации там нет.";
        }
        if ("ntf_other".equals(id)) {
            return "Свой экран. Кнопка «Состав экрана» открывает пункты, среди них «Погода и время».";
        }
        if ("ntfm_weather".equals(id)) {
            return "На этом телефоне пункт не открывается. Скрыть убирает строку.";
        }
        if ("hs_layout".equals(id) || "hs_swipe".equals(id) || "hs_anim".equals(id)) {
            return "Справа живое значение. Его модуль не переписывает.";
        }
        if ("hs_gesture".equals(id) || "hs_lock_layout".equals(id) || "hs_double".equals(id)
                || "hs_media".equals(id) || "hs_pocket".equals(id)) {
            return "Подзаголовок можно заменить. Переключатель остаётся системным.";
        }
        if ("fold_switch".equals(id)) {
            return "Справа живое значение, его модуль не переписывает. Подзаголовок слева можно заменить.";
        }
        if ("fold_scale".equals(id)) {
            return "Подзаголовок: масштаб приложений на главном экране.";
        }
        if ("fold_dual".equals(id)) {
            return "Подзаголовок про два окна.";
        }
        if ("fold_tasks".equals(id)) {
            return "Подзаголовок про панель задач.";
        }
        if ("bat_level".equals(id)) {
            return "Свой экран. Кнопка «Состав экрана» открывает ёмкость и зарядку.";
        }
        if ("bat_save".equals(id)) {
            return "Свой экран. Кнопка «Состав экрана» открывает энергосбережение.";
        }
        if ("bat_mode".equals(id)) {
            return "Справа живое значение, например «Баланс». Его модуль не переписывает.";
        }
        if ("batlv_max".equals(id)) {
            return "Справа живые проценты ёмкости. Их модуль не переписывает.";
        }
        if ("sys_update".equals(id)) {
            return "Отдельная карточка без подписи. Тумблер сверху прячет её, если стоит модуль отключения обновлений.";
        }
        return "";
    }

    public static ArrayList<String> parseLayout(String section, String saved) {
        ArrayList<String> rows = new ArrayList<>();
        if (saved != null && saved.length() > 0) {
            String[] parts = saved.split(",");
            for (int i = 0; i < parts.length; i++) {
                String id = legacy(parts[i].trim());
                if (id == null || id.length() == 0) {
                    continue;
                }
                boolean marker = HomeOrder.isGap(id) || isSep(id) || isBrk(id) || isDyn(id) || isCap(id);
                if (!marker && rows.contains(id)) {
                    continue;
                }
                if (marker || HomeOrder.isUser(id) || item(section, id) != null) {
                    rows.add(id);
                }
            }
        }
        if (rows.isEmpty()) {
            return defaultLayout(section);
        }
        boolean hadUpdate = "system".equals(section) && rows.contains("sys_update");
        ArrayList<String> defaults = defaultLayout(section);
        for (int i = 0; i < defaults.size(); i++) {
            String id = defaults.get(i);
            if (isBrk(id) || HomeOrder.isGap(id) || isSep(id) || isCap(id) || isDyn(id)) {
                continue;
            }
            if (hasCap(rows, id)) {
                continue;
            }
            if (!rows.contains(id)) {
                rows.add(id);
            }
        }
        foldNamedGaps(rows);
        placeThemeTwin(rows);
        tidyFold(section, rows);
        tidySystem(section, rows, hadUpdate);
        return rows;
    }

    /** «Возможно, вы ищете» на складном экране — конец карты. Ниже ничего не правим. */
    private static void tidyFold(String section, ArrayList<String> rows) {
        if (!"fold".equals(section)) {
            return;
        }
        for (int i = rows.size() - 1; i >= 0; i--) {
            String id = rows.get(i);
            if ("fold_split".equals(id) || "fold_float".equals(id) || "fold_seek".equals(id)
                    || (isCap(id) && "fold_seek".equals(capId(id)))) {
                rows.remove(i);
            }
        }
        rows.remove("dyn:fold_seek");
        rows.add("dyn:fold_seek");
    }

    /** Старая карта системы снималась без пункта обновлений. Первый раз ставим его сверху и границу карточки. */
    private static void tidySystem(String section, ArrayList<String> rows, boolean hadUpdate) {
        if (!"system".equals(section) || hadUpdate) {
            return;
        }
        rows.remove("sys_update");
        rows.add(0, "sys_update");
        if (rows.size() < 2 || !isBrk(rows.get(1))) {
            rows.add(1, "brk");
        }
    }

    private static void placeThemeTwin(ArrayList<String> rows) {
        if (rows.contains("disp_dark_card")) {
            return;
        }
        int at = rows.indexOf("disp_light");
        if (at < 0) {
            return;
        }
        rows.add(at + 1, "disp_dark_card");
    }

    private static boolean hasCap(ArrayList<String> rows, String id) {
        for (int i = 0; i < rows.size(); i++) {
            if (isCap(rows.get(i)) && id.equals(capId(rows.get(i)))) {
                return true;
            }
        }
        return false;
    }

    /** Имя уже на отступе. Отдельная пустая граница прямо перед ним не нужна. */
    private static void foldNamedGaps(ArrayList<String> rows) {
        for (int i = 0; i < rows.size() - 1; ) {
            if (isBrk(rows.get(i)) && isCap(rows.get(i + 1))) {
                rows.remove(i);
                continue;
            }
            i++;
        }
    }

    public static String join(ArrayList<String> rows) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rows.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(rows.get(i));
        }
        return sb.toString();
    }

    /** Какому разделу принадлежит заголовок уже открытого экрана. */
    public static String sectionOfScreen(String title, String className) {
        String id = HomeOrder.idForScreen(title);
        // «Живые оповещения» не слой главной карточки уведомлений. Иначе класс дашборда перехватывает экран.
        if ("ntf_live".equals(id)) {
            return null;
        }
        if (has(id)) {
            return id;
        }
        if (className == null) {
            return null;
        }
        String name = className.toLowerCase(java.util.Locale.ROOT);
        if (name.contains("bluetooth")) {
            return "bluetooth";
        }
        if (name.contains("wifisettings")) {
            return "wifi";
        }
        if (name.contains(".wifi.")
                && !name.contains("detail")
                && !name.contains("p2p")
                && !name.contains("config")) {
            return "wifi";
        }
        if (name.contains("locationsettings")) {
            return "location";
        }
        if (name.contains("displaysettings")) {
            return "display";
        }
        if (name.contains("soundsettings")) {
            return "sound";
        }
        if (name.contains("systemdashboard")) {
            return "system";
        }
        if (name.contains("powersave") || name.contains("batterysaver")) {
            return "bat_save";
        }
        if (name.contains("chargelevel") || name.contains("batterycapacity")) {
            return "bat_level";
        }
        if (name.contains("powerusage") || name.contains("batterysettings")) {
            return "battery";
        }
        if (name.contains("connecteddevice") || name.contains("connections") || name.contains("tether")) {
            return "share";
        }
        if (name.contains("homesettings") || name.contains("launchersettings")
                || name.contains("launchersettingsactivity")) {
            return "homescreen";
        }
        if (name.contains("developmentsettings") || name.contains("development_settings")) {
            return "developer";
        }
        if (name.contains("personalactivity") || name.contains(".home.homeactivity")) {
            return "wallpaper";
        }
        if (name.contains("aodhomeactivity")) {
            return "wall_aod";
        }
        return null;
    }

    private static Item row(String id, String title) {
        return new Item(id, title, "row");
    }

    private static Item header(String id, String title) {
        return new Item(id, title, "header");
    }

    private static Item block(String id, String title) {
        return new Item(id, title, "block");
    }

    private static String decode(String raw) {
        try {
            return java.net.URLDecoder.decode(raw, "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }
}
