package ru.nickstokes215.settings1plus;

import java.util.ArrayList;
import java.util.Locale;

/** Карта главной страницы Настроек OnePlus и порядок строк. */
public final class HomeOrder {

    public static final String PREF = "home_order";
    public static final String LAYOUT = "home_layout";
    public static final String CUSTOM = "home_custom";
    public static final String HEAD = "home_head";
    public static final String HEAD_SIZE = "home_head_size";
    public static final String GAP = "gap";
    public static final int TEXT_DEFAULT = 14;

    public static final class Item {
        public final String id;
        public final String title;

        public Item(String id, String title) {
            this.id = id;
            this.title = title;
        }
    }

    /** Как на скрине главной. Аккаунт — отдельный блок, не строка списка. */
    public static final Item[] ITEMS = {
            new Item("airplane", "Авиарежим"),
            new Item("wifi", "Wi-Fi"),
            new Item("bluetooth", "Bluetooth"),
            new Item("mobile", "Мобильная сеть"),
            new Item("share", "Подключение и общий доступ"),
            new Item("fold", "Функции складного экрана"),
            new Item("wallpaper", "Обои и стили"),
            new Item("oxygen", "Oxygen Customizer"),
            new Item("homescreen", "Главный экран и экран блокировки"),
            new Item("display", "Экран и яркость"),
            new Item("sound", "Звуки и вибрация"),
            new Item("notify", "Уведомления и быстрые настройки"),
            new Item("security", "Безопасность и конфиденциальность"),
            new Item("location", "Местоположение"),
            new Item("wellbeing", "Цифровое благополучие и родительский контроль"),
            new Item("apps", "Приложения"),
            new Item("battery", "Батарея"),
            new Item("a11y", "Специальные возможности и удобство"),
            new Item("system", "Система и обновления"),
            new Item("developer", "Параметры разработчика"),
            new Item("about", "Об устройстве"),
            new Item("users", "Пользователи и аккаунты"),
            new Item("google", "Google"),
            new Item("oplus_account", "OnePlus"),
            new Item("help", "Справка и отзывы")
    };

    private HomeOrder() {
    }

    public static ArrayList<String> defaultIds() {
        ArrayList<String> ids = new ArrayList<>();
        for (int i = 0; i < ITEMS.length; i++) {
            ids.add(ITEMS[i].id);
        }
        return ids;
    }

    public static boolean isGap(String token) {
        return token != null && (GAP.equals(token) || token.startsWith(GAP + ":"));
    }

    public static String gapTitle(String token) {
        return gapParts(token)[1];
    }

    public static int gapSize(String token) {
        try {
            return clampSize(Integer.parseInt(gapParts(token)[0]));
        } catch (Throwable t) {
            return TEXT_DEFAULT;
        }
    }

    public static int clampSize(int size) {
        if (size < 11) {
            return 11;
        }
        if (size > 28) {
            return 28;
        }
        return size;
    }

    public static int clampSize(String raw) {
        try {
            return clampSize(Integer.parseInt(raw.trim()));
        } catch (Throwable t) {
            return TEXT_DEFAULT;
        }
    }

    /** [0] — размер в sp, [1] — название. Старый формат gap:название тоже читается. */
    private static String[] gapParts(String token) {
        String[] out = new String[] {String.valueOf(TEXT_DEFAULT), ""};
        if (token == null || !token.startsWith(GAP + ":")) {
            return out;
        }
        String rest = token.substring(GAP.length() + 1);
        int colon = rest.indexOf(':');
        if (colon > 0) {
            String maybeSize = rest.substring(0, colon);
            boolean digits = maybeSize.length() > 0;
            for (int i = 0; i < maybeSize.length(); i++) {
                if (!Character.isDigit(maybeSize.charAt(i))) {
                    digits = false;
                    break;
                }
            }
            if (digits) {
                out[0] = maybeSize;
                out[1] = decode(rest.substring(colon + 1));
                return out;
            }
        }
        out[1] = decode(rest);
        return out;
    }

    private static String decode(String raw) {
        if (raw == null || raw.length() == 0) {
            return "";
        }
        try {
            return java.net.URLDecoder.decode(raw, "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    public static String gapToken(String title, int size) {
        size = clampSize(size);
        if (title == null) {
            title = "";
        }
        title = title.replace('\n', ' ');
        if (title.trim().length() == 0 && size == TEXT_DEFAULT) {
            return GAP;
        }
        try {
            return GAP + ":" + size + ":" + java.net.URLEncoder.encode(title, "UTF-8");
        } catch (Throwable t) {
            return GAP;
        }
    }

    public static String gapToken(String title) {
        return gapToken(title, TEXT_DEFAULT);
    }

    /** Пункты и видимые разрывы карточек, как на скрине. */
    public static ArrayList<String> defaultLayout() {
        ArrayList<String> rows = defaultIds();
        String[] breakAfter = {"a11y", "wellbeing", "notify", "display", "share"};
        for (int i = 0; i < breakAfter.length; i++) {
            int at = rows.indexOf(breakAfter[i]);
            if (at >= 0 && at < rows.size() - 1) {
                rows.add(at + 1, GAP);
            }
        }
        return rows;
    }

    public static ArrayList<String> parseLayout(String saved) {
        ArrayList<String> rows = new ArrayList<>();
        if (saved != null && saved.length() > 0) {
            String[] parts = saved.split(",");
            for (int i = 0; i < parts.length; i++) {
                String id = parts[i].trim();
                if (isGap(id)) {
                    rows.add(id);
                } else if (known(id) && !rows.contains(id)) {
                    rows.add(id);
                }
            }
        }
        if (rows.isEmpty()) {
            return defaultLayout();
        }
        ArrayList<String> defaults = defaultIds();
        for (int i = 0; i < defaults.size(); i++) {
            String id = defaults.get(i);
            if (rows.contains(id)) {
                continue;
            }
            if ("oxygen".equals(id)) {
                int at = rows.indexOf("wallpaper");
                if (at >= 0) {
                    rows.add(at + 1, id);
                    continue;
                }
            }
            if ("oplus_account".equals(id)) {
                int at = rows.indexOf("google");
                if (at >= 0) {
                    rows.add(at + 1, id);
                    continue;
                }
            }
            if ("developer".equals(id)) {
                int at = rows.indexOf("system");
                if (at >= 0) {
                    rows.add(at + 1, id);
                    continue;
                }
            }
            rows.add(id);
        }
        return sanitize(rows);
    }

    public static ArrayList<String> sanitize(ArrayList<String> rows) {
        ArrayList<String> out = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            String id = rows.get(i);
            if (isGap(id)) {
                if (out.isEmpty() || isGap(out.get(out.size() - 1))) {
                    continue;
                }
                out.add(id);
            } else if (id.equals("sep") || id.startsWith("sep:")) {
                out.add(id);
            } else if (known(id) && !out.contains(id)) {
                out.add(id);
            }
        }
        while (!out.isEmpty() && isGap(out.get(0))) {
            out.remove(0);
        }
        while (!out.isEmpty() && isGap(out.get(out.size() - 1))) {
            out.remove(out.size() - 1);
        }
        return out;
    }

    public static ArrayList<String> itemsOnly(ArrayList<String> layout) {
        ArrayList<String> ids = new ArrayList<>();
        for (int i = 0; i < layout.size(); i++) {
            if (!isGap(layout.get(i))) {
                ids.add(layout.get(i));
            }
        }
        return ids;
    }

    public static String titleOf(String id) {
        for (int i = 0; i < ITEMS.length; i++) {
            if (ITEMS[i].id.equals(id)) {
                return ITEMS[i].title;
            }
        }
        return id;
    }

    /** Разрывы как на скрине: конец каждой серой карточки, кроме последней. */
    public static ArrayList<String> defaultGaps() {
        ArrayList<String> gaps = new ArrayList<>();
        gaps.add("share");
        gaps.add("display");
        gaps.add("notify");
        gaps.add("wellbeing");
        gaps.add("a11y");
        return gaps;
    }

    public static java.util.LinkedHashSet<String> parseGaps(String saved) {
        java.util.LinkedHashSet<String> gaps = new java.util.LinkedHashSet<>();
        if (saved == null || saved.length() == 0) {
            gaps.addAll(defaultGaps());
            return gaps;
        }
        String[] parts = saved.split(",");
        for (int i = 0; i < parts.length; i++) {
            String id = parts[i].trim();
            if (known(id)) {
                gaps.add(id);
            }
        }
        return gaps;
    }

    public static String joinGaps(java.util.Set<String> gaps, ArrayList<String> order) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < order.size(); i++) {
            String id = order.get(i);
            if (!gaps.contains(id)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(id);
        }
        return sb.toString();
    }

    /** Сколько пунктов в каждой карточке, если отступ стоит после отмеченных id. */
    public static ArrayList<Integer> chunkSizes(ArrayList<String> ids, java.util.Set<String> gaps) {
        ArrayList<Integer> sizes = new ArrayList<>();
        int run = 0;
        for (int i = 0; i < ids.size(); i++) {
            run++;
            boolean last = i == ids.size() - 1;
            if (!last && gaps.contains(ids.get(i))) {
                sizes.add(run);
                run = 0;
            }
        }
        if (run > 0) {
            sizes.add(run);
        }
        return sizes;
    }

    public static String idForTitle(String title) {
        String key = norm(title);
        if (key.length() == 0) {
            return null;
        }
        if (key.startsWith("система и обнов")) {
            return "system";
        }
        if (key.equals("wi-fi") || key.equals("wifi") || key.equals("wlan")) {
            return "wifi";
        }
        if (key.equals("oxygen customizer") || key.equals("oxygencustomizer")
                || key.equals("кастомизация")) {
            return "oxygen";
        }
        if (key.equals("для разработчиков") || key.equals("параметры разработчика")
                || key.equals("возможности разработчика")) {
            return "developer";
        }
        if (key.equals("мобильная сеть") || key.startsWith("мобильная сеть ")
                || key.equals("мобильные сети") || key.startsWith("мобильные сети ")) {
            return "mobile";
        }
        for (int i = 0; i < ITEMS.length; i++) {
            if (norm(ITEMS[i].title).equals(key)) {
                return ITEMS[i].id;
            }
        }
        return null;
    }

    /**
     * Заголовок уже открытого экрана. Часто короче пункта на главной,
     * поэтому «Главный экран» тоже считается тем же пунктом.
     */
    public static String idForScreen(String title) {
        String id = idForTitle(title);
        if (id != null) {
            return id;
        }
        String key = norm(title);
        if (key.startsWith("главный экран")) {
            return "homescreen";
        }
        if (key.equals("система") || key.startsWith("система и обнов")) {
            return "system";
        }
        if (key.startsWith("экран и яркость")) {
            return "display";
        }
        if (key.startsWith("звуки и вибра")) {
            return "sound";
        }
        if (key.startsWith("другие настройки уведом")) {
            return "ntf_more";
        }
        if (key.startsWith("живые оповещения")) {
            return "ntf_live";
        }
        if (key.startsWith("уведомлени")) {
            return "notify";
        }
        if (key.startsWith("безопасность и конфиденциальность")) {
            return "security";
        }
        if (key.startsWith("специальные возможности")) {
            return "a11y";
        }
        if (key.startsWith("цифровое благополучие")) {
            return "wellbeing";
        }
        if (key.startsWith("подключение и общий")) {
            return "share";
        }
        if (key.startsWith("функции складного")) {
            return "fold";
        }
        if (key.startsWith("всегда включ") || key.equals("always on display")) {
            return "wall_aod";
        }
        if (key.startsWith("обои и стили") || key.equals("обои")) {
            return "wallpaper";
        }
        if (key.startsWith("об устройстве")) {
            return "about";
        }
        if (key.startsWith("пользователи и аккаунт")) {
            return "users";
        }
        if (key.startsWith("мобильная сеть")
                || key.startsWith("мобильные сет")
                || key.startsWith("мобильные данн")
                || key.startsWith("sim-карт")
                || key.startsWith("сим-карт")
                || key.startsWith("сотовая сеть")
                || key.startsWith("сотовая связь")) {
            return "mobile";
        }
        if (key.startsWith("местоположение")) {
            return "location";
        }
        if (key.equals("приложения")) {
            return "apps";
        }
        if (key.startsWith("уровень заряда")) {
            return "bat_level";
        }
        if (key.startsWith("настройки энергосбережения") || key.equals("энергосбережение")) {
            return "bat_save";
        }
        if (key.equals("батарея")) {
            return "battery";
        }
        return null;
    }

    /** Класс системного экрана, если он известен. Пустая строка — не показываем. */
    public static String activityOf(String id) {
        if ("homescreen".equals(id)) {
            return "com.android.launcher.settings.LauncherSettingsActivity";
        }
        if ("wifi".equals(id)) {
            return "com.android.settings.Settings$WifiSettingsActivity";
        }
        if ("bluetooth".equals(id)) {
            return "com.android.settings.Settings$BluetoothSettingsActivity";
        }
        if ("display".equals(id)) {
            return "com.android.settings.Settings$DisplaySettingsActivity";
        }
        if ("sound".equals(id)) {
            return "com.android.settings.Settings$SoundSettingsActivity";
        }
        if ("location".equals(id)) {
            return "com.android.settings.Settings$LocationSettingsActivity";
        }
        if ("security".equals(id)) {
            return "com.android.settings.Settings$SecurityDashboardActivity";
        }
        if ("apps".equals(id)) {
            return "com.android.settings.Settings$ManageApplicationsActivity";
        }
        if ("battery".equals(id)) {
            return "com.android.settings.Settings$PowerUsageSummaryActivity";
        }
        if ("a11y".equals(id)) {
            return "com.android.settings.Settings$AccessibilitySettingsActivity";
        }
        if ("users".equals(id)) {
            return "com.android.settings.Settings$UserSettingsActivity";
        }
        if ("about".equals(id)) {
            return "com.android.settings.Settings$MyDeviceInfoActivity";
        }
        if ("developer".equals(id)) {
            return "com.android.settings.Settings$DevelopmentSettingsDashboardActivity";
        }
        if ("wallpaper".equals(id)) {
            return "com.oplus.wallpapers.personal.PersonalActivity";
        }
        if ("wall_aod".equals(id)) {
            return "com.oplus.aod.activity.AodHomeActivity";
        }
        if ("system".equals(id)) {
            return "com.android.settings.Settings$SystemDashboardActivity";
        }
        if ("mobile".equals(id)) {
            return "com.android.settings.Settings$MobileNetworkListActivity";
        }
        if ("notify".equals(id)) {
            return "com.android.settings.Settings$NotificationDashboardActivity";
        }
        if ("oplus_account".equals(id)) {
            return "com.platform.account.market.open";
        }
        return "";
    }

    /** Пакет экрана. Лаунчер на этом телефоне — com.android.launcher. */
    public static String packageOf(String id) {
        if ("homescreen".equals(id)) {
            return "com.android.launcher";
        }
        if ("wallpaper".equals(id)) {
            return "com.oplus.wallpapers";
        }
        if ("wall_aod".equals(id)) {
            return "com.oplus.aod";
        }
        if ("oplus_account".equals(id)) {
            return "com.oneplus.account";
        }
        if (activityOf(id).length() > 0) {
            return "com.android.settings";
        }
        return "";
    }

    /** Пустая строка — порядок со скрина. Неизвестные id выкидываются, недостающие дописываются в конец. */
    public static ArrayList<String> parse(String saved) {
        ArrayList<String> ids = new ArrayList<>();
        if (saved != null && saved.length() > 0) {
            String[] parts = saved.split(",");
            for (int i = 0; i < parts.length; i++) {
                String id = parts[i].trim();
                if (!known(id) || ids.contains(id)) {
                    continue;
                }
                ids.add(id);
            }
        }
        ArrayList<String> defaults = defaultIds();
        for (int i = 0; i < defaults.size(); i++) {
            if (!ids.contains(defaults.get(i))) {
                ids.add(defaults.get(i));
            }
        }
        if (ids.isEmpty()) {
            return defaults;
        }
        return ids;
    }

    public static String join(ArrayList<String> ids) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(ids.get(i));
        }
        return sb.toString();
    }

    public static boolean isUser(String id) {
        return id != null && id.startsWith("app_");
    }

    public static boolean isFolder(String id) {
        return id != null && id.startsWith("folder_");
    }

    private static boolean known(String id) {
        if (isUser(id) || isFolder(id)) {
            return true;
        }
        for (int i = 0; i < ITEMS.length; i++) {
            if (ITEMS[i].id.equals(id)) {
                return true;
            }
        }
        return false;
    }

    public static String norm(String value) {
        if (value == null) {
            return "";
        }
        String text = value.trim().toLowerCase(Locale.ROOT);
        text = text.replace('ё', 'е');
        text = text.replace('\u2010', '-').replace('\u2011', '-').replace('\u2013', '-');
        text = text.replaceAll("\\s+", " ");
        return text;
    }
}
