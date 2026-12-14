package ru.nickstokes215.settings1plus;

import java.util.ArrayList;
import java.util.LinkedHashMap;

/**
 * Карта внутренних экранов Настроек OnePlus Open, OxygenOS 15.
 * Слой не общий: у каждого раздела главной свой список.
 * Отступ (gap) начинает новую карточку. Разделитель (sep) — строка внутри текущей карточки.
 */
public final class SectionMap {

    public static final String[] SECTIONS = {
            "wifi", "bluetooth", "mobile", "share", "location", "display", "sound", "system"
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

    static {
        MAP.put("wifi", new Item[] {
                row("wifi_main", "Wi-Fi"),
                row("wifi_assist", "Помощник по Wi-Fi"),
                header("wifi_saved", "Сохраненные сети"),
                header("wifi_avail", "Доступные сети")
        });
        MAP.put("bluetooth", new Item[] {
                row("bt_main", "Bluetooth"),
                row("bt_name", "Имя устройства"),
                header("bt_paired", "Сопряженные устройства"),
                header("bt_avail", "Доступные устройства")
        });
        MAP.put("mobile", new Item[] {
                block("mobile_sims", "SIM-карты"),
                row("mobile_calls", "Вызов"),
                row("mobile_inet", "Интернет"),
                row("mobile_auto", "Автоматически переключать SIM-карту для мобильных данных"),
                row("mobile_incall", "Использовать мобильные данные во время вызовов"),
                row("mobile_data", "Мобильные данные"),
                row("mobile_usage", "Трафик данных"),
                row("mobile_esim", "eSIM-карта"),
                row("mobile_beacon", "BeaconLink"),
                row("mobile_roam", "ORoaming"),
                header("mobile_maybe", "Возможно, вы ищете:")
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
                header("loc_recent", "Недавние запросы информации о местоположении"),
                row("loc_safe", "Безопасные места"),
                row("loc_quake", "Оповещения о землетрясениях"),
                row("loc_share", "Передача геоданных Google"),
                row("loc_precise", "Точная геолокация"),
                row("loc_timeline", "Хронология"),
                row("loc_emergency", "Экстренные оповещения")
        });
        MAP.put("display", new Item[] {
                block("disp_theme", "Светлый режим"),
                row("disp_schedule", "Запланировано"),
                row("disp_dark", "Настройки режима затемнения"),
                header("disp_bright_h", "Яркость"),
                block("disp_slider", "Яркость"),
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
                row("disp_full", "Полноэкранный режим для приложений"),
                header("disp_maybe", "Возможно, вы ищете:")
        });
        MAP.put("sound", new Item[] {
                row("snd_captions", "Автоматические субтитры"),
                row("snd_vib_ring", "Вибрация при звонке"),
                row("snd_vib_level", "Интенсивность вибрации"),
                row("snd_mute_media", "Выключить звук мультимедиа в режиме без звука"),
                row("snd_dnd", "Не беспокоить"),
                header("snd_vol", "Громкость"),
                block("snd_sliders", "Ползунки громкости"),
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
                row("snd_more", "Больше"),
                header("snd_maybe", "Возможно, вы ищете:")
        });
        MAP.put("system", new Item[] {
                row("sys_stylus", "Стилус"),
                row("sys_nav", "Навигация в системе"),
                row("sys_lang", "Язык и регион"),
                row("sys_applang", "Языки приложений"),
                row("sys_keyboard", "Клавиатура и способ ввода"),
                row("sys_time", "Дата и время"),
                row("sys_backup", "Резервное копирование и сброс"),
                row("sys_repair", "Режим ремонта"),
                row("sys_dev", "Возможности разработчика"),
                row("sys_recommend", "Рекомендуемые сервисы"),
                header("sys_maybe", "Возможно, вы ищете:")
        });
    }

    private SectionMap() {
    }

    public static boolean has(String section) {
        return section != null && MAP.containsKey(section);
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

    public static String screenTitle(String section) {
        return HomeOrder.titleOf(section);
    }

    public static ArrayList<String> defaultLayout(String section) {
        ArrayList<String> rows = new ArrayList<>();
        Item[] items = items(section);
        for (int i = 0; i < items.length; i++) {
            rows.add(items[i].id);
        }
        return rows;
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

    public static ArrayList<String> parseLayout(String section, String saved) {
        ArrayList<String> rows = new ArrayList<>();
        if (saved != null && saved.length() > 0) {
            String[] parts = saved.split(",");
            for (int i = 0; i < parts.length; i++) {
                String id = parts[i].trim();
                if (id.length() == 0 || rows.contains(id)) {
                    continue;
                }
                if (HomeOrder.isGap(id) || isSep(id) || HomeOrder.isUser(id) || item(section, id) != null) {
                    rows.add(id);
                }
            }
        }
        if (rows.isEmpty()) {
            return defaultLayout(section);
        }
        ArrayList<String> defaults = defaultLayout(section);
        for (int i = 0; i < defaults.size(); i++) {
            if (!rows.contains(defaults.get(i))) {
                rows.add(defaults.get(i));
            }
        }
        return rows;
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
        if (has(id)) {
            return id;
        }
        if (className == null) {
            return null;
        }
        String name = className.toLowerCase(java.util.Locale.ROOT);
        if (name.contains("wifisettings")) {
            return "wifi";
        }
        if (name.contains("bluetoothsettings")) {
            return "bluetooth";
        }
        if (name.contains("mobilenetwork")) {
            return "mobile";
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
        if (name.contains("connecteddevice") || name.contains("connections") || name.contains("tether")) {
            return "share";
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
