package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;

import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Слой одного раздела системных Настроек.
 * Главную не трогает: если на экране есть якорь «Система и обновления», это главная.
 * Живые списки (сети, устройства) не переносятся: двигаются только пункты из карты.
 */
public final class SectionHook {

    private SectionHook() {
    }

    public static boolean owns(Object root, Context context) {
        String section = sectionOf(context);
        if (!SectionMap.has(section)) {
            return false;
        }
        return !treeHasHomeAnchor(root);
    }

    public static void apply(Object root, Context context) {
        String section = sectionOf(context);
        if (!SectionMap.has(section) || context == null || root == null) {
            return;
        }
        if (treeHasHomeAnchor(root)) {
            return;
        }
        try {
            MainHook.markApplying(true);
            HashMap<String, Object> found = new HashMap<>();
            collect(root, section, context, found, 0);
            ArrayList<String> layout = SectionMap.parseLayout(section, pref(context, SectionMap.layoutKey(section)));
            boolean custom = "1".equals(pref(context, SectionMap.customKey(section)));
            paint(found, section, context);
            if (custom) {
                place(root, context, section, layout, found);
            }
            XposedBridge.log("SettingsPlus: слой «" + section + "» обновлён");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: слой раздела не применился");
            XposedBridge.log(t);
        } finally {
            MainHook.markApplying(false);
        }
    }

    private static void paint(HashMap<String, Object> found, String section, Context context) {
        SectionMap.Item[] items = SectionMap.items(section);
        for (int i = 0; i < items.length; i++) {
            Object pref = found.get(items[i].id);
            if (pref == null) {
                continue;
            }
            String title = pref(context, SectionMap.titleKey(section, items[i].id));
            if (title.length() > 0) {
                call(pref, "setTitle", title);
            }
            String summary = pref(context, SectionMap.summaryKey(section, items[i].id));
            if (summary.length() > 0) {
                call(pref, "setSummary", summary);
            }
            if ("1".equals(pref(context, SectionMap.hideKey(section, items[i].id)))) {
                call(pref, "setVisible", Boolean.FALSE);
            }
        }
    }

    private static void place(Object root, Context context, String section, ArrayList<String> layout, HashMap<String, Object> found) {
        boolean structural = false;
        for (int i = 0; i < layout.size(); i++) {
            if (SectionMap.isBrk(layout.get(i))) {
                structural = true;
                break;
            }
        }
        ArrayList<ArrayList<String>> segments = new ArrayList<>();
        ArrayList<String> openers = new ArrayList<>();
        ArrayList<String> current = new ArrayList<>();
        String opener = "";
        for (int i = 0; i < layout.size(); i++) {
            String token = layout.get(i);
            if (SectionMap.isBrk(token) || HomeOrder.isGap(token)) {
                segments.add(current);
                openers.add(opener);
                current = new ArrayList<>();
                opener = token;
                continue;
            }
            current.add(token);
        }
        segments.add(current);
        openers.add(opener);

        int made = 0;
        int catOrder = 0;
        for (int s = 0; s < segments.size(); s++) {
            ArrayList<String> seg = segments.get(s);
            String open = openers.get(s);
            boolean userGap = HomeOrder.isGap(open);
            Object forced = null;
            if (userGap) {
                forced = cardFor(root, context, section, made, HomeOrder.gapTitle(open));
                made++;
                if (forced != null && forced != root) {
                    call(forced, "setOrder", Integer.valueOf(catOrder));
                }
            }
            Object natural = firstLeafParent(seg, found);
            boolean mixed = structural && !userGap && mixedParents(seg, found);
            int inner = 0;
            for (int i = 0; i < seg.size(); i++) {
                String token = seg.get(i);
                if (SectionMap.isSep(token)) {
                    Object host = forced != null ? forced : (natural != null ? natural : root);
                    Object sep = ensureSep(host, context, section, made, SectionMap.sepTitle(token));
                    made++;
                    if (sep != null) {
                        call(sep, "setOrder", Integer.valueOf(inner));
                    }
                    inner += 10;
                    continue;
                }
                if (HomeOrder.isUser(token)) {
                    Object host = forced != null ? forced : (natural != null ? natural : root);
                    UserApps app = UserApps.find(UserApps.parse(pref(context, SectionMap.appsKey(section))), token);
                    if (app != null) {
                        Object pref = ensureApp(host, context, app);
                        if (pref != null && host != null && host != root && call(pref, "getParent") != host) {
                            reparent(pref, host);
                        }
                        if (pref != null) {
                            call(pref, "setOrder", Integer.valueOf(inner));
                        }
                    }
                    inner += 10;
                    continue;
                }
                Object pref = found.get(token);
                if (pref == null) {
                    continue;
                }
                if (isGroup(pref)) {
                    call(pref, "setOrder", Integer.valueOf(catOrder + inner));
                } else {
                    Object dest = forced;
                    if (dest == null && mixed && natural != null && natural != root) {
                        dest = natural;
                    }
                    if (dest != null && dest != root && call(pref, "getParent") != dest) {
                        reparent(pref, dest);
                    }
                    call(pref, "setOrder", Integer.valueOf(inner));
                }
                inner += 10;
            }
            catOrder += 100;
        }
    }

    private static void reparent(Object pref, Object dest) {
        Object old = call(pref, "getParent");
        if (old != null && old != dest) {
            call(old, "removePreference", pref);
        }
        if (call(pref, "getParent") != dest) {
            call(dest, "addPreference", pref);
        }
    }

    private static Object firstLeafParent(ArrayList<String> seg, HashMap<String, Object> found) {
        for (int i = 0; i < seg.size(); i++) {
            Object pref = found.get(seg.get(i));
            if (pref == null || isGroup(pref)) {
                continue;
            }
            return call(pref, "getParent");
        }
        return null;
    }

    private static boolean mixedParents(ArrayList<String> seg, HashMap<String, Object> found) {
        Object first = null;
        for (int i = 0; i < seg.size(); i++) {
            Object pref = found.get(seg.get(i));
            if (pref == null || isGroup(pref)) {
                continue;
            }
            Object parent = call(pref, "getParent");
            if (parent == null) {
                continue;
            }
            if (first == null) {
                first = parent;
            } else if (first != parent) {
                return true;
            }
        }
        return false;
    }

    private static Object cardFor(Object root, Context context, String section, int index, String title) {
        String key = "settings_plus_sec_card_" + section + "_" + index;
        Object existing = call(root, "findPreference", key);
        if (existing == null) {
            existing = findGroupByTitle(root, title);
        }
        if (existing == null) {
            existing = newCategory(root, context);
            if (existing != null) {
                call(existing, "setKey", key);
                call(root, "addPreference", existing);
            }
        }
        if (existing != null && title != null && title.length() > 0) {
            call(existing, "setTitle", title);
        }
        return existing == null ? root : existing;
    }

    private static Object ensureSep(Object host, Context context, String section, int index, String title) {
        String key = "settings_plus_sec_sep_" + section + "_" + index;
        Object pref = call(host, "findPreference", key);
        if (pref == null) {
            pref = newPreference(host, context);
            if (pref == null) {
                return null;
            }
            call(pref, "setKey", key);
            call(pref, "setSelectable", Boolean.FALSE);
            call(pref, "setPersistent", Boolean.FALSE);
            call(host, "addPreference", pref);
        }
        call(pref, "setTitle", title.length() == 0 ? " " : title);
        return pref;
    }

    private static Object ensureApp(Object host, Context context, UserApps app) {
        String key = "settings_plus_sec_" + app.id;
        Object pref = call(host, "findPreference", key);
        if (pref == null) {
            Object root = climb(host);
            if (root != null) {
                pref = call(root, "findPreference", key);
            }
        }
        if (pref == null) {
            pref = newPreference(host, context);
            if (pref == null) {
                return null;
            }
            call(pref, "setKey", key);
            call(pref, "setPersistent", Boolean.FALSE);
            call(pref, "setSelectable", Boolean.TRUE);
            call(host, "addPreference", pref);
        }
        call(pref, "setTitle", app.title);
        try {
            ClassLoader loader = pref.getClass().getClassLoader();
            call(pref, "setOnPreferenceClickListener", click(loader, app.pkg, app.title));
        } catch (Throwable ignored) {
        }
        return pref;
    }

    private static void collect(Object node, String section, Context context, HashMap<String, Object> found, int depth) {
        if (node == null || depth > 8) {
            return;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(node, "getPreferenceCount");
        } catch (Throwable t) {
            return;
        }
        for (int i = 0; i < count; i++) {
            Object child = call(node, "getPreference", Integer.valueOf(i));
            if (child == null) {
                continue;
            }
            String key = stringOf(call(child, "getKey"));
            if (key.startsWith("settings_plus_")) {
                continue;
            }
            String title = stringOf(call(child, "getTitle")).trim();
            String id = match(section, context, title, isGroup(child));
            if (id != null && !found.containsKey(id)) {
                found.put(id, child);
            }
            collect(child, section, context, found, depth + 1);
        }
    }

    private static String match(String section, Context context, String title, boolean group) {
        String key = HomeOrder.norm(title);
        if (key.length() == 0) {
            return null;
        }
        SectionMap.Item[] items = SectionMap.items(section);
        String fallback = null;
        for (int i = 0; i < items.length; i++) {
            String custom = pref(context, SectionMap.titleKey(section, items[i].id));
            boolean same = custom.length() > 0
                    ? HomeOrder.norm(custom).equals(key)
                    : HomeOrder.norm(items[i].title).equals(key);
            if (!same) {
                continue;
            }
            boolean header = "header".equals(items[i].kind);
            if (group == header) {
                return items[i].id;
            }
            if (fallback == null) {
                fallback = items[i].id;
            }
        }
        return fallback;
    }

    private static Object findGroupByTitle(Object node, String title) {
        if (title == null || title.length() == 0) {
            return null;
        }
        String want = HomeOrder.norm(title);
        return findGroup(node, want, 0);
    }

    private static Object findGroup(Object node, String want, int depth) {
        if (node == null || depth > 6) {
            return null;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(node, "getPreferenceCount");
        } catch (Throwable t) {
            return null;
        }
        for (int i = 0; i < count; i++) {
            Object child = call(node, "getPreference", Integer.valueOf(i));
            if (child == null) {
                continue;
            }
            boolean group = isGroup(child);
            if (group && HomeOrder.norm(stringOf(call(child, "getTitle"))).equals(want)) {
                return child;
            }
            if (group) {
                Object nested = findGroup(child, want, depth + 1);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }

    private static boolean treeHasHomeAnchor(Object node) {
        return hasTitle(node, "система и обнов", 0);
    }

    private static boolean hasTitle(Object node, String piece, int depth) {
        if (node == null || depth > 6) {
            return false;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(node, "getPreferenceCount");
        } catch (Throwable t) {
            return false;
        }
        for (int i = 0; i < count; i++) {
            Object child = call(node, "getPreference", Integer.valueOf(i));
            if (child == null) {
                continue;
            }
            if (HomeOrder.norm(stringOf(call(child, "getTitle"))).contains(piece)) {
                return true;
            }
            if (isGroup(child) && hasTitle(child, piece, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    private static String sectionOf(Context context) {
        Activity activity = activityOf(context);
        if (activity == null) {
            return null;
        }
        CharSequence title = activity.getTitle();
        return SectionMap.sectionOfScreen(title == null ? "" : title.toString(), activity.getClass().getName());
    }

    private static Activity activityOf(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                return (Activity) context;
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    private static Object newCategory(Object root, Context context) {
        Object sample = firstGroup(root, 0);
        if (sample != null) {
            try {
                return XposedHelpers.newInstance(sample.getClass(), context);
            } catch (Throwable ignored) {
            }
        }
        String[] names = {
                "androidx.preference.PreferenceCategory",
                "android.support.v7.preference.PreferenceCategory"
        };
        for (int i = 0; i < names.length; i++) {
            try {
                Class<?> clazz = XposedHelpers.findClass(names[i], context.getClassLoader());
                return XposedHelpers.newInstance(clazz, context);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Object newPreference(Object host, Context context) {
        Object sample = firstLeaf(host, 0);
        if (sample != null) {
            try {
                return XposedHelpers.newInstance(sample.getClass(), context);
            } catch (Throwable ignored) {
            }
        }
        try {
            Class<?> clazz = XposedHelpers.findClass("androidx.preference.Preference", context.getClassLoader());
            return XposedHelpers.newInstance(clazz, context);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object firstGroup(Object node, int depth) {
        if (node == null || depth > 5) {
            return null;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(node, "getPreferenceCount");
        } catch (Throwable t) {
            return null;
        }
        for (int i = 0; i < count; i++) {
            Object child = call(node, "getPreference", Integer.valueOf(i));
            if (child != null && isGroup(child) && child != node) {
                return child;
            }
        }
        for (int i = 0; i < count; i++) {
            Object nested = firstGroup(call(node, "getPreference", Integer.valueOf(i)), depth + 1);
            if (nested != null) {
                return nested;
            }
        }
        return null;
    }

    private static Object firstLeaf(Object node, int depth) {
        if (node == null || depth > 6) {
            return null;
        }
        int count;
        try {
            count = (Integer) XposedHelpers.callMethod(node, "getPreferenceCount");
        } catch (Throwable t) {
            return null;
        }
        for (int i = 0; i < count; i++) {
            Object child = call(node, "getPreference", Integer.valueOf(i));
            if (child == null) {
                continue;
            }
            if (!isGroup(child)) {
                return child;
            }
            Object nested = firstLeaf(child, depth + 1);
            if (nested != null) {
                return nested;
            }
        }
        return null;
    }

    private static boolean isGroup(Object object) {
        try {
            XposedHelpers.callMethod(object, "getPreferenceCount");
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Object climb(Object object) {
        Object current = object;
        for (int i = 0; i < 8; i++) {
            Object parent = call(current, "getParent");
            if (parent == null) {
                return current;
            }
            current = parent;
        }
        return current;
    }

    private static Object click(ClassLoader loader, String pkg, String title) {
        Class<?> clazz;
        try {
            clazz = XposedHelpers.findClass("androidx.preference.Preference$OnPreferenceClickListener", loader);
        } catch (Throwable t) {
            clazz = XposedHelpers.findClass("android.support.v7.preference.Preference$OnPreferenceClickListener", loader);
        }
        return Proxy.newProxyInstance(loader, new Class[] {clazz}, (proxy, method, args) -> {
            if ("onPreferenceClick".equals(method.getName()) && args != null && args.length > 0) {
                Context context = (Context) call(args[0], "getContext");
                open(context, pkg, title);
                return Boolean.TRUE;
            }
            return Boolean.FALSE;
        });
    }

    private static void open(Context context, String pkg, String title) {
        if (context == null || pkg == null || pkg.length() == 0) {
            return;
        }
        try {
            PackageManager pm = context.getPackageManager();
            Intent intent = pm.getLaunchIntentForPackage(pkg);
            if (intent == null) {
                Intent probe = new Intent(Intent.ACTION_MAIN);
                probe.addCategory(Intent.CATEGORY_LAUNCHER);
                probe.setPackage(pkg);
                java.util.List<ResolveInfo> list = pm.queryIntentActivities(probe, 0);
                if (list != null && !list.isEmpty()) {
                    ResolveInfo info = list.get(0);
                    intent = new Intent(Intent.ACTION_MAIN);
                    intent.addCategory(Intent.CATEGORY_LAUNCHER);
                    intent.setClassName(info.activityInfo.packageName, info.activityInfo.name);
                }
            }
            if (intent == null) {
                Toast.makeText(context, title + " не найден (" + pkg + ")", Toast.LENGTH_LONG).show();
                return;
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(context, title + " не открылся", Toast.LENGTH_LONG).show();
        }
    }

    private static String pref(Context context, String key) {
        String value = readProvider(context, key);
        if (value == null) {
            value = readXposed(key);
        }
        return value == null ? "" : value.trim();
    }

    private static String readProvider(Context context, String key) {
        try {
            Bundle bundle = context.getContentResolver().call(
                    Uri.parse("content://ru.nickstokes215.settings1plus.prefs"), "get", key, null);
            if (bundle == null) {
                return null;
            }
            return bundle.getString(key);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String readXposed(String key) {
        try {
            Class<?> clazz = XposedHelpers.findClass("de.robv.android.xposed.XSharedPreferences", null);
            Object prefs = XposedHelpers.newInstance(clazz, "ru.nickstokes215.settings1plus", "targets");
            try {
                XposedHelpers.callMethod(prefs, "reload");
            } catch (Throwable ignored) {
            }
            Object value = XposedHelpers.callMethod(prefs, "getString", key, "");
            if (value instanceof String && ((String) value).length() > 0) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Object call(Object object, String name, Object... args) {
        if (object == null) {
            return null;
        }
        try {
            return XposedHelpers.callMethod(object, name, args);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String stringOf(Object object) {
        return object == null ? "" : object.toString();
    }
}
