package ru.nickstokes215.settings1plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.SystemClock;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Locale;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Подписи плиток быстрых настроек. Меняется только текст, дерево SystemUI не трогается.
 */
public final class QsLabels {

    public static final String REFRESH = "ru.nickstokes215.settings1plus.QS_REFRESH";
    private static final int TAG_ITEM = 0x51a71002;

    private static final Item[] ITEMS = {
            new Item("qs_name_auto_on", "qs_name_auto", "Автоповорот", "Авто-\nповорот", true, "автоповорот"),
            new Item("qs_name_hot_on", "qs_name_hot", "Персональная точка доступа", "Точка\nдоступа", true, "персональная точка доступа"),
            new Item("qs_name_gps_on", "qs_name_gps", "Местоположение", "GPS", true, "местоположение"),
            new Item("qs_name_rec_on", "qs_name_rec", "Запись экрана", "Запись\nэкрана", true, "запись экрана"),
            new Item("qs_name_xpl_on", "qs_name_xpl", "X-plore WiFi", "X-Plore\nWi-Fi", true, "x-plore wifi", "x-plore wi-fi", "x-plore wi fi"),
            new Item("qs_name_save_on", "qs_name_save", "Энергосбережение", "Энерго-\nсбережение", true, "энергосбережение")
    };

    private static final String[] LAST = new String[ITEMS.length];

    private static final ThreadLocal<Boolean> BUSY = new ThreadLocal<Boolean>();
    private static final ArrayList<WeakReference<TextView>> SEEN = new ArrayList<WeakReference<TextView>>();
    private static final WeakHashMap<TextView, Float> BASE = new WeakHashMap<TextView, Float>();
    private static boolean receiverOn;
    private static long prefsAt;
    private static String prefsXml = "";

    private QsLabels() {
    }

    public static void install(ClassLoader loader) {
        try {
            Class<?> clazz = XposedHelpers.findClass("android.widget.TextView", loader);
            XposedBridge.hookAllMethods(clazz, "setText", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        rewrite(param);
                    } catch (Throwable ignored) {
                    }
                }
            });
            XposedBridge.log("SettingsPlus: подписи плиток слушаются");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: подписи плиток не хукаются");
        }
    }

    private static void rewrite(XC_MethodHook.MethodHookParam param) {
        if (Boolean.TRUE.equals(BUSY.get())) {
            return;
        }
        if (param.args == null || param.args.length == 0 || !(param.args[0] instanceof CharSequence)) {
            return;
        }
        if (!(param.thisObject instanceof TextView)) {
            return;
        }
        CharSequence incoming = (CharSequence) param.args[0];
        if (incoming.length() == 0 || incoming.length() > 80) {
            return;
        }
        TextView view = (TextView) param.thisObject;
        String raw = incoming.toString();
        int tagged = -1;
        Object mark = view.getTag(TAG_ITEM);
        if (mark instanceof Integer) {
            tagged = ((Integer) mark).intValue();
        }
        String next = chosen(view, raw, tagged);
        if (next == null) {
            return;
        }
        if (!tile(view)) {
            view.post(() -> retile(view, -1));
            scheduleScale(view);
            return;
        }
        Integer found = LOOK.get();
        if (found != null && found.intValue() >= 0) {
            view.setTag(TAG_ITEM, found);
        }
        if (next.equals(raw)) {
            scheduleScale(view);
            return;
        }
        param.args[0] = next;
        if (next.indexOf('\n') >= 0) {
            view.setSingleLine(false);
            if (view.getMaxLines() > 0 && view.getMaxLines() < 2) {
                view.setMaxLines(2);
            }
        }
        remember(view);
        ensureReceiver(view.getContext());
        scheduleScale(view);
    }

    /** Кегль подписи плитки. Исходный размер запоминается, дерево SystemUI не трогается. */
    private static void scheduleScale(TextView view) {
        view.post(new Runnable() {
            @Override
            public void run() {
                applyScale(view);
            }
        });
    }

    private static void applyScale(TextView view) {
        if (view == null || !tileLabel(view)) {
            return;
        }
        int pct = labelPct();
        Float known = BASE.get(view);
        float base = known != null ? known.floatValue() : view.getTextSize();
        if (known == null && base > 0f) {
            BASE.put(view, Float.valueOf(base));
        }
        if (base <= 0f) {
            return;
        }
        float next = base * pct / 100f;
        if (Math.abs(view.getTextSize() - next) < 0.4f) {
            remember(view);
            return;
        }
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, next);
        remember(view);
        ensureReceiver(view.getContext());
    }

    private static boolean tileLabel(TextView view) {
        try {
            if (islandish(view)) {
                return false;
            }
            CharSequence text = view.getText();
            if (text == null) {
                return false;
            }
            String value = text.toString().trim();
            if (value.length() == 0 || value.length() > 48) {
                return false;
            }
            if (value.endsWith("%") && value.length() <= 5) {
                return false;
            }
            String id = entry(view);
            if (id.contains("clock") || id.contains("date") || id.contains("carrier")
                    || id.contains("percent") || id.contains("traffic") || id.contains("marquee")) {
                return false;
            }
            if (id.contains("tile") && (id.contains("label") || id.contains("name") || id.contains("text"))) {
                return true;
            }
            android.view.ViewParent parent = view.getParent();
            for (int i = 0; i < 6 && parent != null; i++) {
                String name = parent.getClass().getName().toLowerCase(Locale.ROOT);
                if (name.contains("tile")) {
                    return true;
                }
                parent = parent.getParent();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static int labelPct() {
        String raw = flag("qs_label_scale", "100");
        if (raw == null) {
            return 100;
        }
        try {
            int pct = Integer.parseInt(raw.trim());
            if (pct >= 60 && pct <= 140) {
                return pct;
            }
        } catch (Throwable ignored) {
        }
        return 100;
    }

    private static int indexOf(String raw, int tagged) {
        if (tagged >= 0 && tagged < ITEMS.length) {
            return tagged;
        }
        String plain = norm(raw);
        if (plain.length() == 0) {
            return -1;
        }
        for (int i = 0; i < ITEMS.length; i++) {
            Item item = ITEMS[i];
            if (same(plain, item.keys) || plain.equals(norm(item.original)) || plain.equals(norm(textOf(item)))) {
                return i;
            }
            if (LAST[i] != null && plain.equals(norm(LAST[i]))) {
                return i;
            }
        }
        return -1;
    }

    private static final ThreadLocal<Integer> LOOK = new ThreadLocal<Integer>();

    /** Свой пункт важнее готового. Суперэнергосбережение не берёт готовую замену обычного режима. */
    private static String chosen(TextView view, String raw, int tagged) {
        LOOK.set(Integer.valueOf(-2));
        int index = indexOf(raw, tagged);
        String custom = null;
        if (index < 0) {
            String blob = customBlob();
            if (blob.length() == 0) {
                return null;
            }
            custom = QsCustom.match(blob, raw);
            if (custom == null) {
                return null;
            }
        }
        if (view != null && islandish(view)) {
            return null;
        }
        if (custom != null) {
            return custom;
        }
        if (index < 0) {
            return null;
        }
        if ("qs_name_save_on".equals(ITEMS[index].onKey) && view != null && superTile(view)) {
            return null;
        }
        LOOK.set(Integer.valueOf(index));
        String next = desired(ITEMS[index]);
        LAST[index] = next;
        return next;
    }

    private static long customAt;
    private static String customCached = "";

    /** Чужой текст уведомления до файла настроек не доходит. Иначе шторка читает XML на каждую строку. */
    private static String customBlob() {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - customAt < 1500L) {
            return customCached;
        }
        customAt = now;
        String blob = flag(QsCustom.KEY, "");
        customCached = blob == null ? "" : blob;
        return customCached;
    }

    private static String desired(Item item) {
        boolean on = !"0".equals(flag(item.onKey, item.defaultOn ? "1" : "0"));
        return on ? textOf(item) : item.original;
    }

    private static boolean same(String plain, String[] keys) {
        for (int i = 0; i < keys.length; i++) {
            if (plain.equals(keys[i])) {
                return true;
            }
        }
        return false;
    }

    private static String textOf(Item item) {
        String value = flag(item.textKey, "");
        if (value == null || value.trim().length() == 0) {
            return item.fallback;
        }
        return value;
    }

    public static void scan(android.view.View root) {
        if (root == null) {
            return;
        }
        try {
            walk(root, 0);
        } catch (Throwable ignored) {
        }
    }

    private static void walk(android.view.View view, int depth) {
        if (view == null || depth > 16) {
            return;
        }
        if (view instanceof TextView) {
            TextView text = (TextView) view;
            CharSequence now = text.getText();
            if (now != null && now.length() > 0 && now.length() <= 80) {
                String next = chosen(text, now.toString(), -1);
                if (next != null && tile(text)) {
                    Integer found = LOOK.get();
                    if (found != null && found.intValue() >= 0) {
                        text.setTag(TAG_ITEM, found);
                    }
                    if (!next.equals(now.toString())) {
                        BUSY.set(Boolean.TRUE);
                        try {
                            text.setText(next);
                            if (next.indexOf('\n') >= 0 && text.getMaxLines() > 0 && text.getMaxLines() < 2) {
                                text.setMaxLines(2);
                            }
                            remember(text);
                        } finally {
                            BUSY.set(Boolean.FALSE);
                        }
                    }
                }
            }
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            int n = group.getChildCount();
            if (n > 80) {
                return;
            }
            for (int i = 0; i < n; i++) {
                walk(group.getChildAt(i), depth + 1);
            }
        }
    }

    /** Остров и шторка делят SystemUI. Перенос плитки сюда не тащим. */
    private static boolean islandish(TextView view) {
        try {
            android.view.ViewParent parent = view.getParent();
            for (int i = 0; i < 10 && parent != null; i++) {
                String name = parent.getClass().getName().toLowerCase(Locale.ROOT);
                if (name.contains("seedling") || name.contains("capsule") || name.contains("fluid")
                        || name.contains("island") || name.contains("livealert")) {
                    return true;
                }
                parent = parent.getParent();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void retile(TextView view, int index) {
        try {
            if (view == null || islandish(view) || !tile(view)) {
                return;
            }
            CharSequence now = view.getText();
            if (now == null) {
                return;
            }
            String next = chosen(view, now.toString(), index);
            if (next == null || next.equals(now.toString())) {
                return;
            }
            BUSY.set(Boolean.TRUE);
            try {
                view.setText(next);
                if (next.indexOf('\n') >= 0 && view.getMaxLines() > 0 && view.getMaxLines() < 2) {
                    view.setMaxLines(2);
                }
                Integer found = LOOK.get();
                if (found != null && found.intValue() >= 0) {
                    view.setTag(TAG_ITEM, found);
                }
                remember(view);
            } finally {
                BUSY.set(Boolean.FALSE);
            }
        } catch (Throwable ignored) {
            BUSY.set(Boolean.FALSE);
        }
    }

    private static boolean superTile(TextView view) {
        try {
            if (superWord(view.getContentDescription()) || superWord(view.getText())) {
                return true;
            }
            android.view.ViewParent parent = view.getParent();
            for (int i = 0; i < 8 && parent != null; i++) {
                String name = parent.getClass().getName().toLowerCase(Locale.ROOT);
                if (name.contains("super") && (name.contains("power") || name.contains("save") || name.contains("battery"))) {
                    return true;
                }
                if (parent instanceof android.view.View) {
                    android.view.View parentView = (android.view.View) parent;
                    if (superWord(parentView.getContentDescription())) {
                        return true;
                    }
                    String spec = specOf(parentView);
                    if (spec.contains("super")) {
                        return true;
                    }
                }
                parent = parent.getParent();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean superWord(CharSequence text) {
        if (text == null) {
            return false;
        }
        String value = text.toString().toLowerCase(Locale.ROOT);
        return value.contains("super") || value.contains("супер");
    }

    private static final java.util.HashMap<String, java.lang.reflect.Field> SPEC_FIELD = new java.util.HashMap<String, java.lang.reflect.Field>();
    private static final java.util.HashSet<String> SPEC_NONE = new java.util.HashSet<String>();

    private static String specOf(android.view.View view) {
        String key = view.getClass().getName();
        if (SPEC_NONE.contains(key)) {
            return "";
        }
        java.lang.reflect.Field field = SPEC_FIELD.get(key);
        if (field == null) {
            field = findSpec(view.getClass());
            if (field == null) {
                SPEC_NONE.add(key);
                return "";
            }
            SPEC_FIELD.put(key, field);
        }
        try {
            Object value = field.get(view);
            if (value instanceof String) {
                return ((String) value).toLowerCase(Locale.ROOT);
            }
            if (value != null) {
                try {
                    Object spec = value.getClass().getMethod("getTileSpec").invoke(value);
                    if (spec instanceof String) {
                        return ((String) spec).toLowerCase(Locale.ROOT);
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static java.lang.reflect.Field findSpec(Class<?> type) {
        Class<?> cursor = type;
        for (int depth = 0; depth < 5 && cursor != null; depth++) {
            if ("android.view.View".equals(cursor.getName())) {
                break;
            }
            java.lang.reflect.Field[] fields = cursor.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                String name = fields[i].getName().toLowerCase(Locale.ROOT);
                if (name.contains("spec") || "mtile".equals(name) || "tile".equals(name)) {
                    fields[i].setAccessible(true);
                    return fields[i];
                }
            }
            cursor = cursor.getSuperclass();
        }
        return null;
    }

    private static boolean tile(TextView view) {
        try {
            String id = entry(view);
            if (id.contains("tile")) {
                return true;
            }
            boolean qs = false;
            android.view.ViewParent parent = view.getParent();
            for (int i = 0; i < 8 && parent != null; i++) {
                String name = parent.getClass().getName().toLowerCase(Locale.ROOT);
                if (name.contains("tile")) {
                    return true;
                }
                if (name.contains(".qs.") || name.contains("quicksettings") || name.contains("oplusqs")) {
                    qs = true;
                }
                parent = parent.getParent();
            }
            return qs && (id.contains("label") || view.getMaxLines() <= 3);
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static String entry(TextView view) {
        try {
            int id = view.getId();
            if (id == 0 || id == android.view.View.NO_ID) {
                return "";
            }
            return view.getResources().getResourceEntryName(id).toLowerCase(Locale.ROOT);
        } catch (Throwable t) {
            return "";
        }
    }

    private static String suffix(String raw) {
        String trimmed = raw.trim();
        int i = trimmed.length();
        while (i > 0) {
            char c = trimmed.charAt(i - 1);
            if (Character.isLetterOrDigit(c) || c == '-' || c == '\n') {
                break;
            }
            i--;
        }
        while (i < trimmed.length() && trimmed.charAt(i) == ' ') {
            i++;
        }
        if (i >= trimmed.length()) {
            return "";
        }
        return trimmed.substring(i);
    }

    private static String norm(String raw) {
        String value = raw.replace('\u00a0', ' ').replace('\n', ' ').trim().toLowerCase(Locale.ROOT);
        value = value.replace('\u2010', '-').replace('\u2011', '-').replace('\u2013', '-').replace('\u2014', '-');
        StringBuilder out = new StringBuilder(value.length());
        boolean space = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == ' ' || c == '\t') {
                space = out.length() > 0;
                continue;
            }
            if (space) {
                out.append(' ');
                space = false;
            }
            out.append(c);
        }
        return out.toString();
    }

    private static void remember(TextView view) {
        for (int i = SEEN.size() - 1; i >= 0; i--) {
            TextView has = SEEN.get(i).get();
            if (has == null) {
                SEEN.remove(i);
                continue;
            }
            if (has == view) {
                return;
            }
        }
        if (SEEN.size() > 64) {
            SEEN.remove(0);
        }
        SEEN.add(new WeakReference<TextView>(view));
    }

    private static void repaint() {
        prefsAt = 0L;
        BUSY.set(Boolean.TRUE);
        try {
            for (int i = SEEN.size() - 1; i >= 0; i--) {
                TextView view = SEEN.get(i).get();
                if (view == null) {
                    SEEN.remove(i);
                    continue;
                }
                try {
                    CharSequence now = view.getText();
                    if (now == null) {
                        continue;
                    }
                    Object mark = view.getTag(TAG_ITEM);
                    int tagged = mark instanceof Integer ? ((Integer) mark).intValue() : -1;
                    String next = chosen(view, now.toString(), tagged);
                    if (next != null && !next.equals(now.toString())) {
                        view.setText(next);
                    }
                    applyScale(view);
                } catch (Throwable ignored) {
                }
            }
        } finally {
            BUSY.set(Boolean.FALSE);
        }
    }

    private static void ensureReceiver(Context context) {
        Tr.attach(context);
        if (receiverOn || context == null) {
            return;
        }
        final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        PrefsBus.pull(app);
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                try {
                    PrefsBus.take(intent);
                    PrefsBus.pull(ctx);
                    repaint();
                } catch (Throwable ignored) {
                }
            }
        };
        try {
            IntentFilter filter = new IntentFilter(REFRESH);
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                app.registerReceiver(receiver, filter);
            }
            receiverOn = true;
        } catch (Throwable ignored) {
        }
    }


    private static Object xprefs;
    private static boolean xprefsTried;
    private static long xprefsAt;

    private static String xposedFlag(String key) {
        try {
            long now = SystemClock.uptimeMillis();
            if (!xprefsTried || xprefs == null || now - xprefsAt > 400L) {
                xprefsTried = true;
                xprefsAt = now;
                Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
                Object prefs = clazz.getConstructor(String.class, String.class)
                        .newInstance("ru.nickstokes215.settings1plus", "targets");
                try {
                    clazz.getMethod("makeWorldReadable").invoke(prefs);
                } catch (Throwable ignored) {
                }
                try {
                    clazz.getMethod("reload").invoke(prefs);
                } catch (Throwable ignored) {
                }
                xprefs = prefs;
            } else if (now - xprefsAt > 200L) {
                xprefsAt = now;
                try {
                    xprefs.getClass().getMethod("reload").invoke(xprefs);
                } catch (Throwable ignored) {
                }
            }
            if (xprefs == null) {
                return null;
            }
            Object value = xprefs.getClass().getMethod("getString", String.class, String.class)
                    .invoke(xprefs, key, null);
            if (!(value instanceof String) || ((String) value).length() == 0) {
                return null;
            }
            return unescape((String) value);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String flag(String key, String fallback) {
        String live = PrefsBus.peek(key);
        if (live != null && live.length() > 0) {
            return live;
        }
        String fromXposed = xposedFlag(key);
        if (fromXposed != null) {
            return fromXposed;
        }
        String xml = prefs();
        if (xml == null || xml.length() == 0) {
            return fallback;
        }
        String needle = "name=\"" + key + "\">";
        int at = xml.indexOf(needle);
        if (at < 0) {
            return fallback;
        }
        int start = at + needle.length();
        int end = xml.indexOf('<', start);
        if (end < start) {
            return fallback;
        }
        String value = xml.substring(start, end).trim();
        if (value.length() == 0) {
            return fallback;
        }
        return unescape(value);
    }

    private static String unescape(String value) {
        return value.replace("\u0026#10;", "\n")
                .replace("\u0026#xA;", "\n")
                .replace("\u0026#xa;", "\n")
                .replace("\\n", "\n")
                .replace("\u0026quot;", "\"")
                .replace("\u0026amp;", "\u0026")
                .replace("\u0026lt;", "<")
                .replace("\u0026gt;", ">");
    }

    private static String prefs() {
        long now = SystemClock.uptimeMillis();
        if (now - prefsAt < 800L && prefsXml != null) {
            return prefsXml;
        }
        prefsAt = now;
        String[] paths = {
                "/data/user/0/ru.nickstokes215.settings1plus/shared_prefs/targets.xml",
                "/data/data/ru.nickstokes215.settings1plus/shared_prefs/targets.xml"
        };
        for (int i = 0; i < paths.length; i++) {
            String text = read(paths[i]);
            if (text != null) {
                prefsXml = text;
                return text;
            }
        }
        prefsXml = "";
        return "";
    }

    private static String read(String path) {
        FileInputStream in = null;
        try {
            File file = new File(path);
            if (!file.isFile() || file.length() > 800000L) {
                return null;
            }
            in = new FileInputStream(file);
            byte[] buf = new byte[(int) file.length()];
            int got = 0;
            while (got < buf.length) {
                int n = in.read(buf, got, buf.length - got);
                if (n < 0) {
                    break;
                }
                got += n;
            }
            return new String(buf, 0, got, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static final class Item {
        final String onKey;
        final String textKey;
        final String original;
        final String fallback;
        final boolean defaultOn;
        final String[] keys;

        Item(String onKey, String textKey, String original, String fallback, boolean defaultOn, String... keys) {
            this.onKey = onKey;
            this.textKey = textKey;
            this.original = original;
            this.fallback = fallback;
            this.defaultOn = defaultOn;
            this.keys = keys;
        }
    }
}
