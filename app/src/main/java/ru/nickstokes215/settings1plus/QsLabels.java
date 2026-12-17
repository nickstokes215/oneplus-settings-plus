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

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Подписи плиток быстрых настроек. Меняется только текст, дерево SystemUI не трогается.
 */
public final class QsLabels {

    private static final Item[] ITEMS = {
            new Item("qs_name_auto_on", "qs_name_auto", "Автоповорот", "Авто-\nповорот", "автоповорот"),
            new Item("qs_name_hot_on", "qs_name_hot", "Персональная точка доступа", "Точка\nдоступа", "персональная точка доступа"),
            new Item("qs_name_gps_on", "qs_name_gps", "Местоположение", "GPS", "местоположение"),
            new Item("qs_name_rec_on", "qs_name_rec", "Запись экрана", "Запись\nэкрана", "запись экрана"),
            new Item("qs_name_xpl_on", "qs_name_xpl", "X-plore WiFi", "X-Plore\nWi-Fi", "x-plore wifi", "x-plore wi-fi", "x-plore wi fi")
    };

    private static final ThreadLocal<Boolean> BUSY = new ThreadLocal<Boolean>();
    private static final ArrayList<WeakReference<TextView>> SEEN = new ArrayList<WeakReference<TextView>>();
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
        if (incoming.length() == 0 || incoming.length() > 48) {
            return;
        }
        TextView view = (TextView) param.thisObject;
        String raw = incoming.toString();
        String next = map(raw);
        if (next == null || next.equals(raw)) {
            return;
        }
        param.args[0] = next;
        if (next.indexOf('\n') >= 0 && view.getMaxLines() > 0 && view.getMaxLines() < 2) {
            view.setMaxLines(2);
        }
        remember(view);
        ensureReceiver(view.getContext());
        QsPower.offer(view);
    }

    private static String map(String raw) {
        String plain = norm(raw);
        if (plain.length() == 0) {
            return null;
        }
        String tail = suffix(raw);
        for (int i = 0; i < ITEMS.length; i++) {
            Item item = ITEMS[i];
            String custom = textOf(item);
            boolean on = !"0".equals(flag(item.onKey, "1"));
            String customNorm = norm(custom);
            boolean hit = same(plain, item.keys) || plain.equals(customNorm) || plain.equals(norm(item.original));
            if (!hit) {
                continue;
            }
            String base = on ? custom : item.original;
            if (tail.length() == 0 || base.endsWith(tail)) {
                return base;
            }
            return base + tail;
        }
        return null;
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
            if (now != null && now.length() > 0 && now.length() <= 48) {
                String next = map(now.toString());
                if (next != null && !next.equals(now.toString())) {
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
        if (SEEN.size() > 32) {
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
                    String next = map(now.toString());
                    if (next != null && !next.equals(now.toString())) {
                        view.setText(next);
                    }
                } catch (Throwable ignored) {
                }
            }
        } finally {
            BUSY.set(Boolean.FALSE);
        }
    }

    private static void ensureReceiver(Context context) {
        if (receiverOn || context == null) {
            return;
        }
        final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                try {
                    repaint();
                } catch (Throwable ignored) {
                }
            }
        };
        try {
            IntentFilter filter = new IntentFilter(QsPower.REFRESH);
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                app.registerReceiver(receiver, filter);
            }
            receiverOn = true;
        } catch (Throwable ignored) {
        }
    }

    private static String flag(String key, String fallback) {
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
            if (!file.isFile() || file.length() > 200000L) {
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
        final String[] keys;

        Item(String onKey, String textKey, String original, String fallback, String... keys) {
            this.onKey = onKey;
            this.textKey = textKey;
            this.original = original;
            this.fallback = fallback;
            this.keys = keys;
        }
    }
}
