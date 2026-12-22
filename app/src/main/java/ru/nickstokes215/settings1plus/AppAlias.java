package ru.nickstokes215.settings1plus;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageItemInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.os.SystemClock;
import android.util.Base64;

import java.io.File;
import java.io.FileInputStream;
import java.util.HashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Имя и значок приложения для всех, кто спрашивает систему, а не базу лаунчера.
 * Лаунчер на рабочем столе свою подпись может помнить отдельно.
 */
public final class AppAlias {

    public static final String KEY = "app_alias_rows";

    private static boolean hooked;
    private static long readAt;
    private static String blob = "";
    private static final HashMap<String, Rule> RULES = new HashMap<String, Rule>();
    private static final HashMap<String, Bitmap> ICONS = new HashMap<String, Bitmap>();

    private AppAlias() {
    }

    public static void install() {
        if (hooked) {
            return;
        }
        try {
            Class<?> clazz = Class.forName("android.content.pm.PackageItemInfo");
            XC_MethodHook names = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    applyName(param);
                }
            };
            XposedBridge.hookAllMethods(clazz, "loadLabel", names);
            try {
                XposedBridge.hookAllMethods(clazz, "loadSafeLabel", names);
            } catch (Throwable ignored) {
            }
            XposedBridge.hookAllMethods(clazz, "loadIcon", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    applyIcon(param);
                }
            });
            hooked = true;
        } catch (Throwable ignored) {
        }
    }

    private static void applyName(XC_MethodHook.MethodHookParam param) {
        try {
            if (!(param.thisObject instanceof PackageItemInfo)) {
                return;
            }
            PackageItemInfo info = (PackageItemInfo) param.thisObject;
            Rule rule = rule(info.packageName);
            if (rule == null || rule.name.length() == 0) {
                return;
            }
            Object result = param.getResult();
            if (!(result instanceof CharSequence)) {
                return;
            }
            String now = result.toString();
            if (now.equals(rule.name)) {
                return;
            }
            if (info instanceof ApplicationInfo || now.equals(rule.original)) {
                param.setResult(rule.name);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void applyIcon(XC_MethodHook.MethodHookParam param) {
        try {
            if (!(param.thisObject instanceof PackageItemInfo) || param.args == null || param.args.length == 0) {
                return;
            }
            PackageItemInfo info = (PackageItemInfo) param.thisObject;
            Rule rule = rule(info.packageName);
            if (rule == null || rule.icon.length() == 0) {
                return;
            }
            Bitmap bitmap = icon(info.packageName, rule.icon);
            if (bitmap == null) {
                return;
            }
            Resources resources = resources(param.args[0]);
            if (resources == null) {
                return;
            }
            param.setResult(new BitmapDrawable(resources, bitmap));
        } catch (Throwable ignored) {
        }
    }

    private static Resources resources(Object manager) {
        try {
            Class<?> type = manager.getClass();
            while (type != null) {
                try {
                    java.lang.reflect.Field field = type.getDeclaredField("mContext");
                    field.setAccessible(true);
                    Object context = field.get(manager);
                    if (context instanceof android.content.Context) {
                        return ((android.content.Context) context).getResources();
                    }
                } catch (NoSuchFieldException ignored) {
                }
                type = type.getSuperclass();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Bitmap icon(String pkg, String encoded) {
        Bitmap cached = ICONS.get(pkg);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        try {
            byte[] raw = Base64.decode(encoded, Base64.DEFAULT);
            Bitmap bitmap = BitmapFactory.decodeByteArray(raw, 0, raw.length);
            if (bitmap != null) {
                ICONS.put(pkg, bitmap);
            }
            return bitmap;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Rule rule(String pkg) {
        if (pkg == null || pkg.length() == 0) {
            return null;
        }
        long now = SystemClock.uptimeMillis();
        if (now - readAt > 2000L) {
            readAt = now;
            String next = readBlob();
            if (!next.equals(blob)) {
                blob = next;
                RULES.clear();
                ICONS.clear();
                parse(next);
            }
        }
        return RULES.get(pkg);
    }

    private static void parse(String raw) {
        if (raw == null || raw.length() == 0) {
            return;
        }
        String[] lines = raw.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].length() == 0) {
                continue;
            }
            String[] field = lines[i].split("\t", -1);
            if (field.length < 3 || field[0].length() == 0) {
                continue;
            }
            Rule rule = new Rule();
            rule.original = field.length > 1 ? field[1] : "";
            rule.name = field.length > 2 ? field[2] : "";
            rule.icon = field.length > 3 ? field[3] : "";
            RULES.put(field[0], rule);
        }
    }

    private static String readBlob() {
        String fromPrefs = xposed();
        if (fromPrefs != null) {
            return fromPrefs;
        }
        String[] paths = {
                "/data/user/0/ru.nickstokes215.settings1plus/shared_prefs/targets.xml",
                "/data/data/ru.nickstokes215.settings1plus/shared_prefs/targets.xml"
        };
        for (int i = 0; i < paths.length; i++) {
            String text = readFile(paths[i]);
            if (text == null) {
                continue;
            }
            String needle = "name=\"" + KEY + "\">";
            int at = text.indexOf(needle);
            if (at < 0) {
                return "";
            }
            int start = at + needle.length();
            int end = text.indexOf("</string>", start);
            if (end < start) {
                return "";
            }
            return unescape(text.substring(start, end));
        }
        return "";
    }

    private static String xposed() {
        try {
            Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
            Object prefs = clazz.getConstructor(String.class, String.class)
                    .newInstance("ru.nickstokes215.settings1plus", "targets");
            try {
                clazz.getMethod("reload").invoke(prefs);
            } catch (Throwable ignored) {
            }
            Object value = clazz.getMethod("getString", String.class, String.class).invoke(prefs, KEY, null);
            if (value instanceof String) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String readFile(String path) {
        FileInputStream in = null;
        try {
            File file = new File(path);
            if (!file.isFile() || file.length() > 1500000L) {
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
        } catch (Throwable ignored) {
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

    private static String unescape(String value) {
        return value.replace("&#10;", "\n")
                .replace("&#9;", "\t")
                .replace("\u0026quot;", "\"")
                .replace("\u0026amp;", "\u0026")
                .replace("\u0026lt;", "<")
                .replace("\u0026gt;", ">");
    }

    public static String format(java.util.List<Row> rows) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (row.pkg == null || row.pkg.length() == 0) {
                continue;
            }
            if (out.length() > 0) {
                out.append('\n');
            }
            out.append(clean(row.pkg));
            out.append('\t');
            out.append(clean(row.original));
            out.append('\t');
            out.append(clean(row.name));
            out.append('\t');
            out.append(row.icon == null ? "" : row.icon);
        }
        return out.toString();
    }

    public static java.util.ArrayList<Row> parseRows(String raw) {
        java.util.ArrayList<Row> rows = new java.util.ArrayList<Row>();
        if (raw == null || raw.length() == 0) {
            return rows;
        }
        String[] lines = raw.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].length() == 0) {
                continue;
            }
            String[] field = lines[i].split("\t", -1);
            if (field.length < 1 || field[0].length() == 0) {
                continue;
            }
            Row row = new Row();
            row.pkg = field[0];
            row.original = field.length > 1 ? field[1] : "";
            row.name = field.length > 2 ? field[2] : "";
            row.icon = field.length > 3 ? field[3] : "";
            rows.add(row);
        }
        return rows;
    }

    private static String clean(String value) {
        if (value == null) {
            return "";
        }
        return value.replace('\n', ' ').replace('\t', ' ').trim();
    }

    public static final class Row {
        public String pkg = "";
        public String original = "";
        public String name = "";
        public String icon = "";
    }

    private static final class Rule {
        String original = "";
        String name = "";
        String icon = "";
    }
}
