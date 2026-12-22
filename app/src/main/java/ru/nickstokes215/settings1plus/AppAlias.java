package ru.nickstokes215.settings1plus;

import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageItemInfo;
import android.content.pm.ResolveInfo;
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

    private static final ThreadLocal<Boolean> IN = new ThreadLocal<Boolean>();
    private static boolean hooked;
    private static boolean watching;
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
        hooked = true;
        XC_MethodHook names = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                applyName(param);
            }
        };
        XC_MethodHook icons = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                applyIcon(param);
            }
        };
        // ApplicationInfo.loadLabel не вызывает родителя, поэтому хук на PackageItemInfo его не видит.
        hook("android.content.pm.ApplicationInfo", "loadLabel", names);
        hook("android.content.pm.ApplicationInfo", "loadIcon", icons);
        hook("android.content.pm.PackageItemInfo", "loadLabel", names);
        hook("android.content.pm.PackageItemInfo", "loadSafeLabel", names);
        hook("android.content.pm.PackageItemInfo", "loadIcon", icons);
        hook("android.content.pm.LauncherActivityInfo", "getLabel", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                applyLauncherName(param);
            }
        });
        hook("android.content.pm.LauncherActivityInfo", "getIcon", iconsForLauncher());
        hook("android.content.pm.LauncherActivityInfo", "getBadgedIcon", iconsForLauncher());
        hook("android.app.ApplicationPackageManager", "getApplicationLabel", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                applyPmName(param);
            }
        });
        hook("android.app.ApplicationPackageManager", "getApplicationIcon", iconsForPm());
        hook("android.app.ApplicationPackageManager", "getActivityIcon", iconsForPm());
        XC_MethodHook stamp = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                stampAny(param.getResult());
            }
        };
        String[] delivered = {
                "getApplicationInfo", "getApplicationInfoAsUser",
                "getPackageInfo", "getPackageInfoAsUser",
                "getInstalledApplications", "getInstalledApplicationsAsUser",
                "getInstalledPackages", "getInstalledPackagesAsUser",
                "queryIntentActivities", "queryIntentActivitiesAsUser",
                "resolveActivity", "resolveActivityAsUser",
                "getActivityInfo", "getActivityInfoAsUser"
        };
        for (int i = 0; i < delivered.length; i++) {
            hook("android.app.ApplicationPackageManager", delivered[i], stamp);
        }
        hook("android.app.ApplicationPackageManager", "getText", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                replaceOriginalText(param);
            }
        });
        XposedBridge.log((String) "SettingsPlus: имена приложений слушаются");
    }

    /** Настройки и лаунчер часто рисуют уже готовую строку и не спрашивают PackageManager. */
    public static void watchLabels() {
        if (watching) {
            return;
        }
        watching = true;
        try {
            XposedBridge.hookAllMethods(android.widget.TextView.class, "setText", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (param.args == null || param.args.length == 0 || !(param.args[0] instanceof CharSequence)) {
                            return;
                        }
                        String raw = param.args[0].toString();
                        if (raw.length() == 0 || raw.length() > 80) {
                            return;
                        }
                        String next = nameForOriginal(raw);
                        if (next != null) {
                            param.args[0] = next;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void stampAny(Object value) {
        try {
            if (value instanceof ApplicationInfo) {
                stamp((ApplicationInfo) value);
            } else if (value instanceof ActivityInfo) {
                ActivityInfo activity = (ActivityInfo) value;
                stamp(activity.applicationInfo);
                Rule found = rule(activity.packageName);
                if (found != null && found.name.length() > 0 && activity.applicationInfo != null) {
                    int appRes = activity.applicationInfo.labelRes;
                    if (activity.labelRes == 0 || activity.labelRes == appRes) {
                        activity.nonLocalizedLabel = found.name;
                    }
                }
            } else if (value instanceof PackageInfo) {
                stamp(((PackageInfo) value).applicationInfo);
            } else if (value instanceof ResolveInfo) {
                ResolveInfo info = (ResolveInfo) value;
                if (info.activityInfo != null) {
                    stampAny(info.activityInfo);
                }
            } else if (value instanceof java.util.List) {
                java.util.List list = (java.util.List) value;
                for (int i = 0; i < list.size(); i++) {
                    stampAny(list.get(i));
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void stamp(ApplicationInfo info) {
        if (info == null) {
            return;
        }
        Rule found = rule(info.packageName);
        if (found == null || found.name.length() == 0) {
            return;
        }
        info.nonLocalizedLabel = found.name;
    }

    private static void replaceOriginalText(XC_MethodHook.MethodHookParam param) {
        try {
            if (param.args == null || param.args.length == 0 || !(param.args[0] instanceof String)) {
                return;
            }
            Rule found = rule((String) param.args[0]);
            if (found == null || found.name.length() == 0) {
                return;
            }
            Object result = param.getResult();
            if (result instanceof CharSequence && same(result.toString(), found.original)) {
                param.setResult(found.name);
            }
        } catch (Throwable ignored) {
        }
    }

    private static String nameForOriginal(String raw) {
        if (raw == null || raw.length() == 0 || raw.length() > 80) {
            return null;
        }
        rule("android");
        for (Rule found : RULES.values()) {
            if (found.original.length() > 0 && found.name.length() > 0
                    && same(raw, found.original) && !same(raw, found.name)) {
                return found.name;
            }
        }
        return null;
    }

    private static boolean sortHooked;

    /** Лаунчер рисует новое имя, а алфавит считает по старому полю. Поле тоже меняем. */
    public static void installSort(ClassLoader loader) {
        if (sortHooked || loader == null) {
            return;
        }
        sortHooked = true;
        XC_MethodHook lists = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                rewriteGraph(param.thisObject);
                if (param.args == null) {
                    return;
                }
                for (int i = 0; i < param.args.length; i++) {
                    rewriteGraph(param.args[i]);
                }
            }
        };
        XC_MethodHook compare = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                rewriteArgs(param);
            }
        };
        String[] holders = {
                "com.android.launcher3.allapps.AlphabeticalAppsList",
                "com.android.launcher3.allapps.AllAppsStore",
                "com.android.launcher3.allapps.OplusAlphabeticalAppsList",
                "com.oplus.launcher.allapps.OplusAlphabeticalAppsList",
                "com.android.launcher.allapps.AlphabeticalAppsList"
        };
        for (int i = 0; i < holders.length; i++) {
            hookLoaded(loader, holders[i], "setApps", lists);
            hookLoaded(loader, holders[i], "onAppsUpdated", lists);
            hookLoaded(loader, holders[i], "updateItemSections", lists);
        }
        String[] comparators = {
                "com.android.launcher3.allapps.AppInfoComparator",
                "com.android.launcher3.util.LabelComparator",
                "com.android.launcher.allapps.AppInfoComparator",
                "com.oplus.launcher.allapps.AppInfoComparator"
        };
        for (int i = 0; i < comparators.length; i++) {
            hookLoaded(loader, comparators[i], "compare", compare);
        }
        hookBoot("java.text.Collator", compare);
        hookBoot("java.text.RuleBasedCollator", compare);
        hookBoot("android.icu.text.Collator", compare);
        hookBoot("android.icu.text.RuleBasedCollator", compare);
        try {
            XposedBridge.hookAllMethods(java.util.Collections.class, "sort", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args != null && param.args.length > 0) {
                        rewriteGraph(param.args[0]);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        XposedBridge.log((String) "SettingsPlus: сортировка лаунчера по новому имени");
    }

    private static void hookLoaded(ClassLoader loader, String className, String method, XC_MethodHook callback) {
        try {
            Class<?> clazz = Class.forName(className, false, loader);
            XposedBridge.hookAllMethods(clazz, method, callback);
        } catch (Throwable ignored) {
        }
    }

    private static void hookBoot(String className, XC_MethodHook callback) {
        try {
            Class<?> clazz = Class.forName(className);
            XposedBridge.hookAllMethods(clazz, "compare", callback);
        } catch (Throwable ignored) {
        }
    }

    private static void rewriteArgs(XC_MethodHook.MethodHookParam param) {
        if (param.args == null) {
            return;
        }
        for (int i = 0; i < param.args.length; i++) {
            Object arg = param.args[i];
            if (arg instanceof String) {
                String next = nameForOriginal((String) arg);
                if (next != null) {
                    param.args[i] = next;
                }
            } else {
                rewriteGraph(arg);
            }
        }
    }

    private static void rewriteGraph(Object value) {
        if (value == null) {
            return;
        }
        if (value instanceof java.util.List) {
            java.util.List list = (java.util.List) value;
            for (int i = 0; i < list.size() && i < 400; i++) {
                rewriteTitles(list.get(i));
            }
            return;
        }
        rewriteTitles(value);
        try {
            Class<?> type = value.getClass();
            int depth = 0;
            while (type != null && depth < 3 && !type.getName().startsWith("android.view.")) {
                java.lang.reflect.Field[] fields = type.getDeclaredFields();
                for (int i = 0; i < fields.length; i++) {
                    if ((fields[i].getModifiers() & java.lang.reflect.Modifier.STATIC) != 0) {
                        continue;
                    }
                    if (!java.util.List.class.isAssignableFrom(fields[i].getType())) {
                        continue;
                    }
                    fields[i].setAccessible(true);
                    Object nested = fields[i].get(value);
                    if (nested instanceof java.util.List) {
                        java.util.List list = (java.util.List) nested;
                        for (int n = 0; n < list.size() && n < 400; n++) {
                            rewriteTitles(list.get(n));
                        }
                    }
                }
                type = type.getSuperclass();
                depth++;
            }
        } catch (Throwable ignored) {
        }
    }

    private static void rewriteTitles(Object item) {
        String pkg = itemPackage(item);
        if (pkg == null) {
            return;
        }
        Rule found = rule(pkg);
        if (found == null || found.original.length() == 0 || found.name.length() == 0) {
            return;
        }
        try {
            Class<?> type = item.getClass();
            int depth = 0;
            while (type != null && depth < 6) {
                java.lang.reflect.Field[] fields = type.getDeclaredFields();
                for (int i = 0; i < fields.length; i++) {
                    java.lang.reflect.Field field = fields[i];
                    if ((field.getModifiers() & java.lang.reflect.Modifier.STATIC) != 0) {
                        continue;
                    }
                    Class<?> kind = field.getType();
                    if (kind != String.class && !CharSequence.class.isAssignableFrom(kind)) {
                        continue;
                    }
                    field.setAccessible(true);
                    Object current = field.get(item);
                    if (!(current instanceof CharSequence)) {
                        continue;
                    }
                    String text = current.toString();
                    if (!same(text, found.original) || same(text, found.name)) {
                        continue;
                    }
                    try {
                        field.set(item, found.name);
                    } catch (Throwable ignored) {
                    }
                }
                type = type.getSuperclass();
                depth++;
            }
        } catch (Throwable ignored) {
        }
    }

    private static String itemPackage(Object item) {
        if (item == null) {
            return null;
        }
        try {
            Object name = null;
            try {
                name = item.getClass().getMethod("getTargetComponent").invoke(item);
            } catch (Throwable ignored) {
            }
            if (!(name instanceof android.content.ComponentName)) {
                Class<?> type = item.getClass();
                int depth = 0;
                while (type != null && depth < 6 && !(name instanceof android.content.ComponentName)) {
                    try {
                        java.lang.reflect.Field field = type.getDeclaredField("componentName");
                        field.setAccessible(true);
                        name = field.get(item);
                    } catch (NoSuchFieldException ignored) {
                    }
                    type = type.getSuperclass();
                    depth++;
                }
            }
            if (name instanceof android.content.ComponentName) {
                return ((android.content.ComponentName) name).getPackageName();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void hook(String className, String method, XC_MethodHook callback) {
        try {
            Class<?> clazz = Class.forName(className);
            XposedBridge.hookAllMethods(clazz, method, callback);
        } catch (Throwable ignored) {
        }
    }

    private static XC_MethodHook iconsForLauncher() {
        return new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                String pkg = packageOf(param.thisObject);
                putIcon(param, pkg);
            }
        };
    }

    private static XC_MethodHook iconsForPm() {
        return new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.args == null || param.args.length == 0) {
                    return;
                }
                Object arg = param.args[0];
                String pkg = null;
                if (arg instanceof String) {
                    pkg = (String) arg;
                } else if (arg instanceof ApplicationInfo) {
                    pkg = ((ApplicationInfo) arg).packageName;
                } else if (arg instanceof android.content.ComponentName) {
                    pkg = ((android.content.ComponentName) arg).getPackageName();
                }
                putIcon(param, pkg);
            }
        };
    }

    private static void applyLauncherName(XC_MethodHook.MethodHookParam param) {
        try {
            String pkg = packageOf(param.thisObject);
            Rule rule = rule(pkg);
            if (rule == null || rule.name.length() == 0) {
                return;
            }
            param.setResult(rule.name);
        } catch (Throwable ignored) {
        }
    }

    private static void applyPmName(XC_MethodHook.MethodHookParam param) {
        try {
            if (param.args == null || param.args.length == 0) {
                return;
            }
            Object arg = param.args[0];
            String pkg = arg instanceof ApplicationInfo ? ((ApplicationInfo) arg).packageName : null;
            Rule rule = rule(pkg);
            if (rule == null || rule.name.length() == 0) {
                return;
            }
            param.setResult(rule.name);
        } catch (Throwable ignored) {
        }
    }

    private static String packageOf(Object info) {
        if (info == null) {
            return null;
        }
        try {
            Object name = info.getClass().getMethod("getComponentName").invoke(info);
            if (name instanceof android.content.ComponentName) {
                return ((android.content.ComponentName) name).getPackageName();
            }
        } catch (Throwable ignored) {
        }
        try {
            Object app = info.getClass().getMethod("getApplicationInfo").invoke(info);
            if (app instanceof ApplicationInfo) {
                return ((ApplicationInfo) app).packageName;
            }
        } catch (Throwable ignored) {
        }
        return null;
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
            if (info instanceof ApplicationInfo || same(now, rule.original) || same(now, rule.name)) {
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
            param.setResult(drawable(bitmap, param.args == null || param.args.length == 0 ? null : param.args[0]));
        } catch (Throwable ignored) {
        }
    }

    private static void putIcon(XC_MethodHook.MethodHookParam param, String pkg) {
        try {
            Rule rule = rule(pkg);
            if (rule == null || rule.icon.length() == 0) {
                return;
            }
            Bitmap bitmap = icon(pkg, rule.icon);
            if (bitmap == null) {
                return;
            }
            Object source = param.args != null && param.args.length > 0 ? param.args[0] : param.thisObject;
            param.setResult(drawable(bitmap, source));
        } catch (Throwable ignored) {
        }
    }

    private static BitmapDrawable drawable(Bitmap bitmap, Object source) {
        Resources resources = resources(source);
        if (resources != null) {
            return new BitmapDrawable(resources, bitmap);
        }
        return new BitmapDrawable(bitmap);
    }

    private static boolean same(String left, String right) {
        if (left == null || right == null) {
            return false;
        }
        return left.replace('\u00a0', ' ').trim().equalsIgnoreCase(right.replace('\u00a0', ' ').trim());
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
        if (Boolean.TRUE.equals(IN.get())) {
            return RULES.get(pkg);
        }
        long now = SystemClock.uptimeMillis();
        if (now - readAt > 800L) {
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
        if (fromPrefs != null && fromPrefs.length() > 0) {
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
                continue;
            }
            int start = at + needle.length();
            int end = text.indexOf("</string>", start);
            if (end < start) {
                continue;
            }
            return unescape(text.substring(start, end));
        }
        String via = viaProvider();
        return via == null ? "" : via;
    }

    private static String viaProvider() {
        if (android.os.Process.myUid() == 1000 || Boolean.TRUE.equals(IN.get())) {
            return null;
        }
        android.content.Context context = appContext();
        if (context == null) {
            return null;
        }
        IN.set(Boolean.TRUE);
        try {
            android.os.Bundle bundle = context.getContentResolver().call(
                    android.net.Uri.parse("content://ru.nickstokes215.settings1plus.prefs"),
                    "get",
                    KEY,
                    null);
            if (bundle == null) {
                return "";
            }
            String value = bundle.getString(KEY);
            return value == null ? "" : value;
        } catch (Throwable ignored) {
            return null;
        } finally {
            IN.set(Boolean.FALSE);
        }
    }

    private static android.content.Context appContext() {
        try {
            Class<?> thread = Class.forName("android.app.ActivityThread");
            Object app = thread.getMethod("currentApplication").invoke(null);
            if (app instanceof android.content.Context) {
                return (android.content.Context) app;
            }
        } catch (Throwable ignored) {
        }
        return null;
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
