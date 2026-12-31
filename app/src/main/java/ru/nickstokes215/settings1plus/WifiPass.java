package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Строка «Пароль» на экране «Об этой сети».
 * Пароль читается из сохранённой конфигурации этого телефона, в журнал не пишется.
 */
public final class WifiPass {

    private static final String KEY = "settings_plus_wifi_pass";
    /** Пусто и «1» — строка есть. «0» — человек выключил её в блоке «Поведение». */
    private static final String TOGGLE = "wifi_pass_show";

    private WifiPass() {
    }

    public static void install(ClassLoader loader) {
        String[] names = {
                "androidx.preference.Preference",
                "android.support.v7.preference.Preference",
                "com.coui.appcompat.preference.COUIPreference",
                "com.coui.appcompat.preference.COUIJumpPreference"
        };
        for (int i = 0; i < names.length; i++) {
            hookBind(loader, names[i]);
        }
    }

    private static void hookBind(ClassLoader loader, String className) {
        try {
            Class<?> clazz = XposedHelpers.findClass(className, loader);
            XposedBridge.hookAllMethods(clazz, "onBindViewHolder", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!KEY.equals(stringOf(call(param.thisObject, "getKey")))) {
                        return;
                    }
                    if (param.args == null || param.args.length == 0) {
                        return;
                    }
                    Object itemObject;
                    try {
                        itemObject = XposedHelpers.getObjectField(param.args[0], "itemView");
                    } catch (Throwable t) {
                        return;
                    }
                    if (!(itemObject instanceof android.view.View)) {
                        return;
                    }
                    android.view.View item = (android.view.View) itemObject;
                    hideJump(item);
                    refreshSecret(param.thisObject);
                    item.setLongClickable(true);
                    item.setOnLongClickListener(new android.view.View.OnLongClickListener() {
                        @Override
                        public boolean onLongClick(android.view.View v) {
                            copy(v.getContext(), stringOf(call(param.thisObject, "getSummary")));
                            return true;
                        }
                    });
                }
            });
        } catch (Throwable ignored) {
        }
    }

    public static boolean owns(Context context) {
        Tr.attach(context);
        Activity activity = activityOf(context);
        if (activity == null) {
            return false;
        }
        String title = HomeOrder.norm(String.valueOf(activity.getTitle()));
        if (title.contains("об этой сети") || title.contains("network details")) {
            return true;
        }
        String name = activity.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        return name.contains("networkdetail")
                || name.contains("wifidetail")
                || name.contains("wifinetworkdetails")
                || name.contains("accesspointdetail");
    }

    public static void apply(Object root, Context context) {
        Tr.attach(context);
        if (root == null || context == null || !owns(context)) {
            return;
        }
        try {
            MainHook.markApplying(true);
            if (!shown(context)) {
                dropRow(root);
                return;
            }
            String secret = secretOf(context, root);
            Object host = hostFor(root);
            if (host == null) {
                host = root;
            }
            Object pref = call(host, "findPreference", KEY);
            if (pref == null) {
                Object screen = call(root, "findPreference", KEY);
                pref = screen;
            }
            if (pref != null && pref.getClass().getName().toLowerCase(java.util.Locale.ROOT).contains("jump")) {
                Object parent = call(pref, "getParent");
                if (parent != null) {
                    call(parent, "removePreference", pref);
                }
                pref = null;
            }
            if (pref == null) {
                pref = newRow(host, context);
                if (pref == null) {
                    return;
                }
                call(pref, "setKey", KEY);
                call(pref, "setPersistent", Boolean.FALSE);
                call(pref, "setSelectable", Boolean.TRUE);
                call(pref, "setIconSpaceReserved", Boolean.FALSE);
                try {
                    call(pref, "setWidgetLayoutResource", Integer.valueOf(0));
                } catch (Throwable ignored) {
                }
                call(pref, "setOrder", Integer.valueOf(-50));
                call(host, "addPreference", pref);
            }
            call(pref, "setTitle", Tr.t("Пароль"));
            call(pref, "setSummary", secret);
            try {
                call(pref, "setWidgetLayoutResource", Integer.valueOf(0));
            } catch (Throwable ignored) {
            }
            try {
                ClassLoader loader = pref.getClass().getClassLoader();
                call(pref, "setOnPreferenceClickListener", copyClick(loader));
            } catch (Throwable ignored) {
            }
            call(host, "notifyHierarchyChanged");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: пароль сети не показался");
            XposedBridge.log(t);
        } finally {
            MainHook.markApplying(false);
        }
    }

    private static boolean shown(Context context) {
        Tr.attach(context);
        String value = readPref(context, TOGGLE);
        return value == null || value.length() == 0 || !"0".equals(value);
    }

    private static void dropRow(Object root) {
        Object pref = call(root, "findPreference", KEY);
        if (pref == null) {
            return;
        }
        Object parent = call(pref, "getParent");
        if (parent != null) {
            call(parent, "removePreference", pref);
        }
    }

    private static String readPref(Context context, String key) {
        Tr.attach(context);
        if (context != null) {
            try {
                Bundle bundle = context.getContentResolver().call(
                        Uri.parse("content://ru.nickstokes215.settings1plus.prefs"), "get", key, null);
                if (bundle != null) {
                    String value = bundle.getString(key);
                    if (value != null && value.length() > 0) {
                        return value;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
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

    private static Object hostFor(Object root) {
        Object found = findByTitle(root, Tr.t("уровень сигнала"), 0);
        if (found == null) {
            found = findByTitle(root, "signal strength", 0);
        }
        if (found == null) {
            return root;
        }
        Object parent = call(found, "getParent");
        return parent == null ? root : parent;
    }

    private static Object findByTitle(Object node, String piece, int depth) {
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
            if (HomeOrder.norm(stringOf(call(child, "getTitle"))).contains(piece)) {
                return child;
            }
            Object nested = findByTitle(child, piece, depth + 1);
            if (nested != null) {
                return nested;
            }
        }
        return null;
    }

    private static Object newRow(Object host, Context context) {
        Tr.attach(context);
        // Сначала обычная строка без стрелки. Jump рисует «>», как будто это переход.
        String[] names = {
                "com.coui.appcompat.preference.COUIPreference",
                "androidx.preference.Preference",
                "com.coui.appcompat.preference.COUIJumpPreference"
        };
        for (int i = 0; i < names.length; i++) {
            try {
                Class<?> clazz = XposedHelpers.findClass(names[i], context.getClassLoader());
                try {
                    return XposedHelpers.newInstance(clazz, context);
                } catch (Throwable ignored) {
                    return XposedHelpers.newInstance(clazz, context, null);
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /** Пароль только этой страницы. Общий список и текущее подключение сами по себе не берём. */
    private static String secretOf(Context context, Object root) {
        Tr.attach(context);
        Activity activity = activityOf(context);
        ArrayList<Hit> hits = pageHits(activity);
        ArrayList<Saved> saved = loadSaved(context);
        fillFromHits(saved, hits);
        int netId = pageNetworkId(activity);
        if (netId >= 0) {
            String byId = secretById(saved, netId);
            if (knownAnswer(byId)) {
                note(activity, true);
                return byId;
            }
            String mem = secretForId(hits, netId);
            if (knownAnswer(mem)) {
                note(activity, true);
                return mem;
            }
        }
        String ssid = pageSsid(activity, root);
        if (usableSsid(ssid)) {
            String byName = secretBySsid(saved, ssid);
            if (knownAnswer(byName)) {
                note(activity, true);
                return byName;
            }
            String mem = secretFor(hits, HomeOrder.norm(unquote(ssid)));
            if (knownAnswer(mem)) {
                note(activity, true);
                return mem;
            }
        }
        ArrayList<String> texts = pageTexts(activity, root);
        String shown = secretByTexts(saved, texts);
        if (knownAnswer(shown)) {
            note(activity, true);
            return shown;
        }
        String fromHit = secretByHitTexts(hits, texts);
        if (knownAnswer(fromHit)) {
            note(activity, true);
            return fromHit;
        }
        note(activity, false);
        return "неизвестно";
    }

    private static final HashSet<Integer> NOTED = new HashSet<Integer>();

    /** В журнал пишется только факт, не сам пароль. */
    private static void note(Activity activity, boolean found) {
        Tr.attach(activity);
        if (activity == null) {
            return;
        }
        int key = System.identityHashCode(activity) * 2 + (found ? 1 : 0);
        if (!NOTED.add(Integer.valueOf(key))) {
            return;
        }
        if (found) {
            XposedBridge.log("SettingsPlus: пароль этой сети прочитан");
        } else {
            XposedBridge.log("SettingsPlus: страница не назвала сохранённую сеть, пароль не подставлен");
        }
    }

    private static ArrayList<Hit> pageHits(Activity activity) {
        Tr.attach(activity);
        ArrayList<Hit> hits = new ArrayList<>();
        if (activity == null) {
            return hits;
        }
        ArrayList<Object> bag = new ArrayList<>();
        bag.add(activity);
        collectFragments(activity, bag);
        HashSet<Object> seen = new HashSet<>();
        for (int i = 0; i < bag.size(); i++) {
            collectHits(bag.get(i), hits, seen, 0);
        }
        return hits;
    }

    private static final class Saved {
        String ssid = "";
        int networkId = -1;
        String secret = "";
    }

    private static ArrayList<Saved> loadSaved(Context context) {
        Tr.attach(context);
        ArrayList<Saved> out = new ArrayList<>();
        if (context == null) {
            return out;
        }
        try {
            Object wm = context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            Object raw = call(wm, "getPrivilegedConfiguredNetworks");
            if (!(raw instanceof List)) {
                raw = call(wm, "getConfiguredNetworks");
            }
            if (!(raw instanceof List)) {
                return out;
            }
            List<?> list = (List<?>) raw;
            for (int i = 0; i < list.size(); i++) {
                Object config = list.get(i);
                if (config == null) {
                    continue;
                }
                Saved row = new Saved();
                row.ssid = unquote(stringOf(read(config, "SSID"))).trim();
                if (row.ssid.length() == 0) {
                    row.ssid = unquote(stringOf(call(config, "getWifiSsid"))).trim();
                }
                Object id = read(config, "networkId");
                if (id instanceof Integer) {
                    row.networkId = ((Integer) id).intValue();
                }
                row.secret = fromConfig(config);
                if (row.ssid.length() == 0 && row.networkId < 0) {
                    continue;
                }
                out.add(row);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** Секрет со страницы дописывается только к той же сети, не к первой в списке. */
    private static void fillFromHits(ArrayList<Saved> saved, ArrayList<Hit> hits) {
        for (int i = 0; i < saved.size(); i++) {
            Saved row = saved.get(i);
            if (knownAnswer(row.secret)) {
                continue;
            }
            for (int n = 0; n < hits.size(); n++) {
                Hit hit = hits.get(n);
                boolean idMatch = row.networkId >= 0 && row.networkId == hit.networkId;
                boolean nameMatch = usableSsid(row.ssid) && sameSsid(row.ssid, hit.ssid);
                if ((idMatch || nameMatch) && knownAnswer(hit.secret)) {
                    row.secret = hit.secret;
                    break;
                }
            }
        }
    }

    private static String secretById(ArrayList<Saved> saved, int netId) {
        String secret = "";
        boolean got = false;
        for (int i = 0; i < saved.size(); i++) {
            Saved row = saved.get(i);
            if (row.networkId != netId || !knownAnswer(row.secret)) {
                continue;
            }
            if (!got) {
                secret = row.secret;
                got = true;
                continue;
            }
            if (!secret.equals(row.secret)) {
                return "";
            }
        }
        return got ? secret : "";
    }

    private static String secretBySsid(ArrayList<Saved> saved, String ssid) {
        String want = HomeOrder.norm(unquote(ssid));
        String secret = "";
        boolean got = false;
        for (int i = 0; i < saved.size(); i++) {
            Saved row = saved.get(i);
            if (!want.equals(HomeOrder.norm(unquote(row.ssid))) || !knownAnswer(row.secret)) {
                continue;
            }
            if (!got) {
                secret = row.secret;
                got = true;
                continue;
            }
            if (!secret.equals(row.secret)) {
                return "";
            }
        }
        return got ? secret : "";
    }

    private static String secretForId(ArrayList<Hit> hits, int netId) {
        String secret = "";
        boolean got = false;
        for (int i = 0; i < hits.size(); i++) {
            Hit hit = hits.get(i);
            if (hit.networkId != netId || !knownAnswer(hit.secret)) {
                continue;
            }
            if (!got) {
                secret = hit.secret;
                got = true;
                continue;
            }
            if (!secret.equals(hit.secret)) {
                return "";
            }
        }
        return got ? secret : "";
    }

    private static String secretByTexts(ArrayList<Saved> saved, ArrayList<String> texts) {
        return secretByNames(texts, new NameSecret() {
            @Override
            public String secret(String name) {
                return secretBySsid(saved, name);
            }
        });
    }

    private static String secretByHitTexts(ArrayList<Hit> hits, ArrayList<String> texts) {
        return secretByNames(texts, new NameSecret() {
            @Override
            public String secret(String name) {
                return secretFor(hits, HomeOrder.norm(unquote(name)));
            }
        });
    }

    private interface NameSecret {
        String secret(String name);
    }

    /** Сначала точное имя на экране. Если точного нет — одно имя с коротким хвостом вроде «(5 ГГц)». */
    private static String secretByNames(ArrayList<String> texts, NameSecret source) {
        String exactName = "";
        String exactSecret = "";
        String looseName = "";
        String looseSecret = "";
        int loose = 0;
        for (int i = 0; i < texts.size(); i++) {
            String text = texts.get(i);
            if (!candidateName(text)) {
                continue;
            }
            String hit = source.secret(text);
            if (!knownAnswer(hit)) {
                continue;
            }
            String norm = HomeOrder.norm(unquote(text));
            if (exactName.length() == 0) {
                exactName = norm;
                exactSecret = hit;
            } else if (!exactName.equals(norm)) {
                return "";
            }
        }
        if (exactName.length() > 0) {
            return exactSecret;
        }
        for (int i = 0; i < texts.size(); i++) {
            String text = texts.get(i);
            if (text == null || text.length() == 0 || text.length() > 48) {
                continue;
            }
            String normText = HomeOrder.norm(unquote(text));
            String trimmed = trimTail(normText);
            if (trimmed.length() == 0 || !candidateName(trimmed)) {
                continue;
            }
            String hit = source.secret(trimmed);
            if (!knownAnswer(hit)) {
                continue;
            }
            String matched = HomeOrder.norm(trimmed);
            if (loose == 0) {
                looseName = matched;
                looseSecret = hit;
                loose = 1;
            } else if (!looseName.equals(matched)) {
                return "";
            }
        }
        return loose == 1 ? looseSecret : "";
    }

    private static String trimTail(String normText) {
        int cut = normText.indexOf(" (");
        if (cut < 0) {
            cut = normText.indexOf(" —");
        }
        if (cut < 0) {
            cut = normText.indexOf(" -");
        }
        if (cut < 2) {
            return "";
        }
        return normText.substring(0, cut).trim();
    }

    private static boolean candidateName(String text) {
        if (!usableSsid(text) || detailLabel(text) || looksLikeClass(text)) {
            return false;
        }
        String n = HomeOrder.norm(text);
        return !n.equals("неизвестно") && !n.equals("пароль") && !n.equals("password");
    }

    private static boolean looksLikeClass(String text) {
        if (text == null) {
            return false;
        }
        String n = text.trim();
        return n.contains("/") || n.startsWith("com.") || n.startsWith("android.") || n.contains("WifiEntry");
    }

    private static int pageNetworkId(Activity activity) {
        Tr.attach(activity);
        if (activity == null) {
            return -1;
        }
        int id = idFromIntent(activity.getIntent());
        if (id >= 0) {
            return id;
        }
        ArrayList<Object> bag = new ArrayList<>();
        collectFragments(activity, bag);
        for (int i = 0; i < bag.size(); i++) {
            Object args = call(bag.get(i), "getArguments");
            if (args instanceof Bundle) {
                int found = idFromBundle((Bundle) args);
                if (found >= 0) {
                    return found;
                }
            }
        }
        return -1;
    }

    private static int idFromIntent(Intent intent) {
        if (intent == null || intent.getExtras() == null) {
            return -1;
        }
        return idFromBundle(intent.getExtras());
    }

    private static int idFromBundle(Bundle bundle) {
        if (bundle == null) {
            return -1;
        }
        for (String key : bundle.keySet()) {
            if (key == null) {
                continue;
            }
            Object value;
            try {
                value = bundle.get(key);
            } catch (Throwable t) {
                continue;
            }
            if (value instanceof Bundle) {
                int nested = idFromBundle((Bundle) value);
                if (nested >= 0) {
                    return nested;
                }
                continue;
            }
            String low = key.toLowerCase(java.util.Locale.ROOT);
            if (!low.contains("networkid") && !low.contains("network_id") && !low.contains("netid")) {
                continue;
            }
            if (value instanceof Integer && ((Integer) value).intValue() >= 0) {
                return ((Integer) value).intValue();
            }
            if (value instanceof Long) {
                long wide = ((Long) value).longValue();
                if (wide >= 0 && wide <= Integer.MAX_VALUE) {
                    return (int) wide;
                }
            }
        }
        return -1;
    }

    private static ArrayList<String> pageTexts(Activity activity, Object root) {
        Tr.attach(activity);
        ArrayList<String> out = new ArrayList<>();
        if (activity != null) {
            addText(out, stringOf(activity.getTitle()));
            addText(out, SectionHook.chromeTitle(activity));
            try {
                collectViewText(activity.getWindow().getDecorView(), out, 0);
            } catch (Throwable ignored) {
            }
        }
        collectPrefTexts(root, out, 0);
        return out;
    }

    private static void addText(ArrayList<String> out, String raw) {
        if (raw == null || out.size() > 80) {
            return;
        }
        String text = unquote(raw).trim();
        if (text.length() == 0 || text.length() > 48) {
            return;
        }
        out.add(text);
    }

    private static void collectViewText(android.view.View view, ArrayList<String> out, int depth) {
        if (view == null || depth > 16 || out.size() > 80) {
            return;
        }
        if (view instanceof android.widget.TextView) {
            CharSequence text = ((android.widget.TextView) view).getText();
            addText(out, text == null ? "" : text.toString());
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            int count = Math.min(group.getChildCount(), 24);
            for (int i = 0; i < count; i++) {
                collectViewText(group.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static void collectPrefTexts(Object node, ArrayList<String> out, int depth) {
        if (node == null || depth > 6 || out.size() > 80) {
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
            addText(out, stringOf(call(child, "getTitle")));
            addText(out, stringOf(call(child, "getSummary")));
            collectPrefTexts(child, out, depth + 1);
        }
    }

    private static void refreshSecret(Object pref) {
        try {
            Context context = (Context) call(pref, "getContext");
            String fresh = secretOf(context, climb(pref));
            String now = stringOf(call(pref, "getSummary"));
            if (!knownAnswer(fresh)) {
                return;
            }
            if (fresh.equals(now)) {
                return;
            }
            if (placeholder(fresh) && !placeholder(now) && now.length() > 0) {
                return;
            }
            call(pref, "setSummary", fresh);
        } catch (Throwable ignored) {
        }
    }

    private static Object climb(Object pref) {
        Object cursor = pref;
        for (int i = 0; i < 8 && cursor != null; i++) {
            Object parent = call(cursor, "getParent");
            if (parent == null) {
                return cursor;
            }
            cursor = parent;
        }
        return cursor;
    }

    private static String pageSsid(Activity activity, Object root) {
        Tr.attach(activity);
        if (activity == null) {
            String early = ssidFromPrefs(root);
            return usableSsid(early) ? early : "";
        }
        String fromIntent = ssidFromIntent(activity);
        if (usableSsid(fromIntent)) {
            return fromIntent;
        }
        ArrayList<Object> bag = new ArrayList<>();
        bag.add(activity);
        collectFragments(activity, bag);
        for (int i = 0; i < bag.size(); i++) {
            String found = ssidFromObject(bag.get(i), 0);
            if (usableSsid(found)) {
                return found;
            }
        }
        String title = unquote(stringOf(activity.getTitle())).trim();
        if (usableSsid(title)) {
            return title;
        }
        String chrome = unquote(SectionHook.chromeTitle(activity)).trim();
        if (usableSsid(chrome)) {
            return chrome;
        }
        String fromPrefs = ssidFromPrefs(root);
        if (usableSsid(fromPrefs)) {
            return fromPrefs;
        }
        return "";
    }

    private static String ssidFromIntent(Activity activity) {
        Tr.attach(activity);
        try {
            Intent intent = activity.getIntent();
            if (intent != null && intent.getExtras() != null) {
                String found = ssidFromBundle(intent.getExtras());
                if (usableSsid(found)) {
                    return found;
                }
            }
            ArrayList<Object> bag = new ArrayList<>();
            collectFragments(activity, bag);
            for (int i = 0; i < bag.size(); i++) {
                Object args = call(bag.get(i), "getArguments");
                if (args instanceof Bundle) {
                    String found = ssidFromBundle((Bundle) args);
                    if (usableSsid(found)) {
                        return found;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String ssidFromBundle(Bundle bundle) {
        if (bundle == null) {
            return "";
        }
        for (String key : bundle.keySet()) {
            if (key == null) {
                continue;
            }
            Object value;
            try {
                value = bundle.get(key);
            } catch (Throwable t) {
                continue;
            }
            if (value instanceof Bundle) {
                String nested = ssidFromBundle((Bundle) value);
                if (usableSsid(nested)) {
                    return nested;
                }
                continue;
            }
            String low = key.toLowerCase(java.util.Locale.ROOT);
            boolean hint = low.contains("ssid") || low.contains("wifi") || low.contains("entry")
                    || low.contains("networkname") || low.contains("apname") || low.contains("ap_name");
            if (!hint || value == null || value instanceof List || value instanceof Map) {
                continue;
            }
            String raw = stringOf(value);
            String parsed = ssidFromEntryKey(raw);
            if (usableSsid(parsed)) {
                return parsed;
            }
            String text = unquote(raw).trim();
            if (usableSsid(text) && !looksLikeClass(text)) {
                return text;
            }
            String parsedObject = ssidOf(value);
            if (usableSsid(parsedObject)) {
                return parsedObject;
            }
        }
        return "";
    }

    /** Имя сети только из поля этой страницы, не из списка всех сохранённых. */
    private static String ssidFromObject(Object object, int depth) {
        if (object == null || depth > 2) {
            return "";
        }
        Class<?> clazz = object.getClass();
        while (clazz != null && clazz != Object.class) {
            Field[] fields = clazz.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                String name = fields[i].getName().toLowerCase(java.util.Locale.ROOT);
                if (!isEntryField(name)) {
                    continue;
                }
                try {
                    fields[i].setAccessible(true);
                    Object value = fields[i].get(object);
                    String ssid = ssidOf(value);
                    if (usableSsid(ssid)) {
                        return ssid;
                    }
                } catch (Throwable ignored) {
                }
            }
            clazz = clazz.getSuperclass();
        }
        if (depth >= 2) {
            return "";
        }
        clazz = object.getClass();
        while (clazz != null && clazz != Object.class) {
            Field[] fields = clazz.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                try {
                    fields[i].setAccessible(true);
                    Object value = fields[i].get(object);
                    if (value == null) {
                        continue;
                    }
                    String type = value.getClass().getName();
                    if (!type.contains("Wifi") && !type.contains("Controller") && !type.contains("Detail")) {
                        continue;
                    }
                    if (type.startsWith("java.")) {
                        continue;
                    }
                    String nested = ssidFromObject(value, depth + 1);
                    if (usableSsid(nested)) {
                        return nested;
                    }
                } catch (Throwable ignored) {
                }
            }
            clazz = clazz.getSuperclass();
        }
        return "";
    }

    private static boolean isEntryField(String name) {
        if (name.contains("list") || name.contains("manager") || name.contains("cache") || name.contains("listener")) {
            return false;
        }
        return name.contains("wifientry")
                || name.contains("accesspoint")
                || name.contains("wificonfig")
                || name.equals("mentry")
                || name.equals("mconfig");
    }

    private static String ssidOf(Object entry) {
        if (entry == null) {
            return "";
        }
        String type = entry.getClass().getName();
        if (type.contains("WifiConfiguration")) {
            return unquote(stringOf(read(entry, "SSID"))).trim();
        }
        String ssid = unquote(stringOf(call(entry, "getSsid"))).trim();
        if (usableSsid(ssid)) {
            return ssid;
        }
        ssid = unquote(stringOf(call(entry, "getSsidStr"))).trim();
        if (usableSsid(ssid)) {
            return ssid;
        }
        ssid = unquote(stringOf(call(entry, "getTitle"))).trim();
        if (usableSsid(ssid)) {
            return ssid;
        }
        return unquote(stringOf(read(entry, "SSID"))).trim();
    }

    private static boolean usableSsid(String text) {
        if (text == null) {
            return false;
        }
        String n = HomeOrder.norm(unquote(text).trim());
        if (n.length() == 0 || n.length() > 32) {
            return false;
        }
        if (n.equals("null") || n.equals("0x") || n.equals("<unknown ssid>")) {
            return false;
        }
        if (n.contains("об этой сети") || n.contains("network detail") || n.contains("сведен")) {
            return false;
        }
        if (n.equals("wi-fi") || n.equals("wifi") || n.equals("wlan")) {
            return false;
        }
        return true;
    }

    private static String passwordFromEntry(Activity activity, String ssid) {
        Tr.attach(activity);
        if (activity == null) {
            return "";
        }
        String want = HomeOrder.norm(unquote(ssid));
        ArrayList<Object> bag = new ArrayList<>();
        bag.add(activity);
        collectFragments(activity, bag);
        for (int i = 0; i < bag.size(); i++) {
            String found = passFromObject(bag.get(i), want, 0);
            if (found.length() > 0) {
                return found;
            }
        }
        return "";
    }

    private static String passFromObject(Object object, String want, int depth) {
        if (object == null || depth > 2) {
            return "";
        }
        Class<?> clazz = object.getClass();
        while (clazz != null && clazz != Object.class) {
            Field[] fields = clazz.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                String name = fields[i].getName().toLowerCase(java.util.Locale.ROOT);
                if (!isEntryField(name)) {
                    continue;
                }
                try {
                    fields[i].setAccessible(true);
                    String found = passOf(fields[i].get(object), want);
                    if (found.length() > 0) {
                        return found;
                    }
                } catch (Throwable ignored) {
                }
            }
            clazz = clazz.getSuperclass();
        }
        if (depth >= 2) {
            return "";
        }
        clazz = object.getClass();
        while (clazz != null && clazz != Object.class) {
            Field[] fields = clazz.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                try {
                    fields[i].setAccessible(true);
                    Object value = fields[i].get(object);
                    if (value == null) {
                        continue;
                    }
                    String type = value.getClass().getName();
                    if (!type.contains("Wifi") && !type.contains("Controller") && !type.contains("Detail")) {
                        continue;
                    }
                    if (type.startsWith("java.")) {
                        continue;
                    }
                    String nested = passFromObject(value, want, depth + 1);
                    if (nested.length() > 0) {
                        return nested;
                    }
                } catch (Throwable ignored) {
                }
            }
            clazz = clazz.getSuperclass();
        }
        return "";
    }

    private static String passOf(Object entry, String want) {
        if (entry == null) {
            return "";
        }
        String type = entry.getClass().getName();
        if (type.contains("WifiConfiguration")) {
            if (!want.equals(HomeOrder.norm(unquote(stringOf(read(entry, "SSID")))))) {
                return "";
            }
            return fromConfig(entry);
        }
        if (!want.equals(HomeOrder.norm(ssidOf(entry)))) {
            return "";
        }
        Object config = call(entry, "getWifiConfiguration");
        if (config != null) {
            String secret = fromConfig(config);
            if (secret.length() > 0) {
                return secret;
            }
        }
        String direct = unquote(stringOf(call(entry, "getPassword")));
        if (direct.length() == 0) {
            direct = unquote(stringOf(call(entry, "getPsk")));
        }
        if (direct.length() > 0 && !direct.equals("null") && !direct.equals("*")) {
            return direct;
        }
        return "";
    }

    private static void collectFragments(Object host, ArrayList<Object> bag) {
        collectFragments(host, bag, 0);
    }

    private static void collectFragments(Object host, ArrayList<Object> bag, int depth) {
        if (host == null || depth > 4) {
            return;
        }
        String[] methods = {"getSupportFragmentManager", "getFragmentManager", "getChildFragmentManager"};
        for (int i = 0; i < methods.length; i++) {
            try {
                Object manager = XposedHelpers.callMethod(host, methods[i]);
                Object raw = XposedHelpers.callMethod(manager, "getFragments");
                if (!(raw instanceof List)) {
                    continue;
                }
                List<?> list = (List<?>) raw;
                for (int n = 0; n < list.size(); n++) {
                    Object fragment = list.get(n);
                    if (fragment != null && !bag.contains(fragment)) {
                        bag.add(fragment);
                        collectFragments(fragment, bag, depth + 1);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static String fromConfig(Object config) {
        String psk = unquote(stringOf(read(config, "preSharedKey")));
        if (psk.length() > 0 && !psk.equals("*") && !psk.equals("null")) {
            return psk;
        }
        String phrase = unquote(stringOf(call(config, "getPassphrase")));
        if (phrase.length() > 0 && !phrase.equals("*") && !phrase.equals("null")) {
            return phrase;
        }
        String extra = fieldSecret(config);
        if (extra.length() > 0) {
            return extra;
        }
        Object wep = read(config, "wepKeys");
        if (wep instanceof String[]) {
            String[] keys = (String[]) wep;
            for (int i = 0; i < keys.length; i++) {
                String key = unquote(keys[i] == null ? "" : keys[i]);
                if (key.length() > 0 && !key.equals("null")) {
                    return key;
                }
            }
        }
        Object none = read(config, "allowedKeyManagement");
        if (none != null && none.toString().contains("{0}")) {
            return Tr.t("У этой сети пароля нет.");
        }
        return "";
    }

    private static String fromSaved(Context context, String ssid) {
        Tr.attach(context);
        if (ssid.length() == 0) {
            return "";
        }
        try {
            Object wm = context.getSystemService(Context.WIFI_SERVICE);
            Object raw = XposedHelpers.callMethod(wm, "getPrivilegedConfiguredNetworks");
            if (!(raw instanceof List)) {
                return "";
            }
            String want = HomeOrder.norm(unquote(ssid));
            List<?> list = (List<?>) raw;
            for (int i = 0; i < list.size(); i++) {
                Object config = list.get(i);
                if (config == null) {
                    continue;
                }
                String name = HomeOrder.norm(unquote(stringOf(read(config, "SSID"))));
                if (!want.equals(name)) {
                    continue;
                }
                return fromConfig(config);
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String ssidFromEntryKey(String raw) {
        if (raw == null) {
            return "";
        }
        String text = raw;
        int mark = text.indexOf("STANDARD:");
        if (mark >= 0) {
            text = text.substring(mark + "STANDARD:".length());
        }
        int open = text.indexOf('"');
        int close = open >= 0 ? text.indexOf('"', open + 1) : -1;
        if (open >= 0 && close > open) {
            return text.substring(open + 1, close);
        }
        return "";
    }

    private static void hideJump(android.view.View view) {
        if (view == null) {
            return;
        }
        int id = view.getId();
        if (id == 16908312) {
            view.setVisibility(android.view.View.GONE);
        } else if (id != android.view.View.NO_ID) {
            try {
                String entry = view.getResources().getResourceEntryName(id);
                if (entry != null) {
                    String low = entry.toLowerCase(java.util.Locale.ROOT);
                    if (low.contains("jump") || low.contains("arrow") || low.contains("assign")) {
                        view.setVisibility(android.view.View.GONE);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                hideJump(group.getChildAt(i));
            }
        }
    }

    private static Object copyClick(ClassLoader loader) {
        Class<?> clazz;
        try {
            clazz = XposedHelpers.findClass("androidx.preference.Preference$OnPreferenceClickListener", loader);
        } catch (Throwable t) {
            clazz = XposedHelpers.findClass("android.support.v7.preference.Preference$OnPreferenceClickListener", loader);
        }
        return Proxy.newProxyInstance(loader, new Class[] {clazz}, (proxy, method, args) -> {
            if (!"onPreferenceClick".equals(method.getName()) || args == null || args.length == 0) {
                return Boolean.FALSE;
            }
            String live = stringOf(call(args[0], "getSummary"));
            if (placeholder(live)) {
                return Boolean.TRUE;
            }
            Context context = (Context) call(args[0], "getContext");
            copy(context, live);
            return Boolean.TRUE;
        });
    }

    private static boolean placeholder(String text) {
        if (text == null) {
            return true;
        }
        String n = text.trim();
        return n.length() == 0
                || n.equals("неизвестно")
                || n.startsWith("У этой")
                || n.startsWith("Пароль не")
                || n.startsWith("Для «");
    }

    private static void copy(Context context, String text) {
        Tr.attach(context);
        if (context == null || placeholder(text)) {
            return;
        }
        try {
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("wifi", text));
            Toast.makeText(context, Tr.t("Пароль скопирован"), Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(context, Tr.t("Скопировать не вышло"), Toast.LENGTH_SHORT).show();
        }
    }

    private static final class Hit {
        String ssid = "";
        String secret = "";
        int networkId = -1;
    }

    private static void collectHits(Object object, ArrayList<Hit> hits, HashSet<Object> seen, int depth) {
        if (object == null || depth > 5 || seen.contains(object)) {
            return;
        }
        Class<?> type = object.getClass();
        if (type.isPrimitive() || type.isArray()) {
            return;
        }
        String typeName = type.getName();
        if (typeName.startsWith("java.lang.") || typeName.startsWith("android.view.")
                || typeName.startsWith("android.graphics.") || typeName.startsWith("android.widget.")) {
            return;
        }
        seen.add(object);
        Hit self = hitOf(object);
        if (self != null) {
            hits.add(self);
        }
        if (depth >= 5) {
            return;
        }
        Class<?> clazz = type;
        while (clazz != null && clazz != Object.class) {
            Field[] fields = clazz.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                String name = fields[i].getName().toLowerCase(java.util.Locale.ROOT);
                if (name.contains("cache") || name.contains("listener")
                        || name.contains("callback") || name.contains("adapter")
                        || name.contains("saved") || name.contains("scan")
                        || name.contains("history") || name.contains("configured")) {
                    continue;
                }
                try {
                    fields[i].setAccessible(true);
                    Object value = fields[i].get(object);
                    if (value == null || value instanceof String || value instanceof Number || value instanceof Boolean) {
                        continue;
                    }
                    if (value instanceof List) {
                        List<?> nested = (List<?>) value;
                        if (nested.size() > 0 && nested.size() <= 6 && depth < 4) {
                            for (int n = 0; n < nested.size(); n++) {
                                collectHits(nested.get(n), hits, seen, depth + 1);
                            }
                        }
                        continue;
                    }
                    if (value instanceof Map || value.getClass().isArray()) {
                        continue;
                    }
                    String valueType = value.getClass().getName();
                    if (valueType.startsWith("java.") && valueType.indexOf("Wifi") < 0) {
                        continue;
                    }
                    boolean interesting = valueType.contains("Wifi") || valueType.contains("wifi")
                            || valueType.contains("Detail") || valueType.contains("Controller")
                            || valueType.contains("Entry") || valueType.contains("Access")
                            || valueType.contains("Fragment") || valueType.contains("ViewModel")
                            || depth < 2;
                    if (!interesting) {
                        continue;
                    }
                    collectHits(value, hits, seen, depth + 1);
                } catch (Throwable ignored) {
                }
            }
            clazz = clazz.getSuperclass();
        }
    }

    private static Hit hitOf(Object entry) {
        if (entry == null) {
            return null;
        }
        String type = entry.getClass().getName();
        boolean config = type.contains("WifiConfiguration");
        boolean wifiEntry = type.contains("WifiEntry") || type.contains("AccessPoint");
        if (!config && !wifiEntry) {
            return null;
        }
        Hit hit = new Hit();
        hit.ssid = ssidOf(entry);
        if (config) {
            hit.secret = fromConfig(entry);
            Object id = read(entry, "networkId");
            if (id instanceof Integer) {
                hit.networkId = ((Integer) id).intValue();
            }
        } else {
            Object nested = call(entry, "getWifiConfiguration");
            if (nested != null) {
                if (hit.ssid.length() == 0) {
                    hit.ssid = ssidOf(nested);
                }
                hit.secret = fromConfig(nested);
                Object id = read(nested, "networkId");
                if (id instanceof Integer) {
                    hit.networkId = ((Integer) id).intValue();
                }
            }
            if (hit.secret.length() == 0) {
                String direct = unquote(stringOf(call(entry, "getPassword")));
                if (direct.length() == 0) {
                    direct = unquote(stringOf(call(entry, "getPsk")));
                }
                if (direct.length() > 0 && !direct.equals("null") && !direct.equals("*")) {
                    hit.secret = direct;
                }
            }
        }
        if (hit.ssid.length() == 0 && hit.secret.length() == 0) {
            return null;
        }
        return hit;
    }

    private static String secretFor(ArrayList<Hit> hits, String want) {
        for (int i = 0; i < hits.size(); i++) {
            Hit hit = hits.get(i);
            if (!want.equals(HomeOrder.norm(unquote(hit.ssid)))) {
                continue;
            }
            if (knownAnswer(hit.secret)) {
                return hit.secret;
            }
        }
        return "";
    }

    /** Один секрет на странице. Две разные сети — не угадываем. */
    private static String onlySecret(ArrayList<Hit> hits) {
        String secret = "";
        String ssid = "";
        boolean got = false;
        for (int i = 0; i < hits.size(); i++) {
            Hit hit = hits.get(i);
            if (!knownAnswer(hit.secret)) {
                continue;
            }
            if (!got) {
                secret = hit.secret;
                ssid = hit.ssid;
                got = true;
                continue;
            }
            if (!secret.equals(hit.secret) || !sameSsid(ssid, hit.ssid)) {
                return "";
            }
        }
        return got ? secret : "";
    }

    private static String onlySsid(ArrayList<Hit> hits) {
        String ssid = "";
        boolean got = false;
        for (int i = 0; i < hits.size(); i++) {
            if (!usableSsid(hits.get(i).ssid)) {
                continue;
            }
            if (!got) {
                ssid = hits.get(i).ssid;
                got = true;
                continue;
            }
            if (!sameSsid(ssid, hits.get(i).ssid)) {
                return "";
            }
        }
        return got ? ssid : "";
    }

    private static boolean sameSsid(String left, String right) {
        return HomeOrder.norm(unquote(left)).equals(HomeOrder.norm(unquote(right)));
    }

    private static boolean knownAnswer(String text) {
        return text != null && text.length() > 0 && !text.equals("неизвестно");
    }

    private static String ssidFromPrefs(Object node) {
        ArrayList<String> found = new ArrayList<>();
        collectPrefSsid(node, found, 0);
        if (found.size() == 1) {
            return found.get(0);
        }
        return "";
    }

    private static void collectPrefSsid(Object node, ArrayList<String> found, int depth) {
        if (node == null || depth > 6 || found.size() > 1) {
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
            String title = unquote(stringOf(call(child, "getTitle"))).trim();
            if (usableSsid(title) && !detailLabel(title)) {
                String key = HomeOrder.norm(title);
                boolean seen = false;
                for (int n = 0; n < found.size(); n++) {
                    if (HomeOrder.norm(found.get(n)).equals(key)) {
                        seen = true;
                        break;
                    }
                }
                if (!seen) {
                    found.add(title);
                }
            }
            collectPrefSsid(child, found, depth + 1);
        }
    }

    private static boolean detailLabel(String title) {
        String n = HomeOrder.norm(title);
        return n.contains("сигнал")
                || n.contains("signal")
                || n.contains("частот")
                || n.contains("frequency")
                || n.contains("безопас")
                || n.equals("security")
                || n.contains("mac-")
                || n.contains("mac адрес")
                || n.contains("mac address")
                || n.equals("ip")
                || n.contains("ip-адрес")
                || n.contains("ip address")
                || n.contains("шлюз")
                || n.contains("gateway")
                || n.contains("dns")
                || n.contains("скорост")
                || n.contains("speed")
                || n.contains("забыт")
                || n.contains("forget")
                || n.contains("автоподключ")
                || n.contains("парол")
                || n.contains("password")
                || n.contains("конфиден")
                || n.contains("privacy")
                || n.contains("протокол")
                || n.contains("скрыт")
                || n.contains("hidden")
                || n.contains("подключен")
                || n.equals("connected")
                || n.contains("сохранен")
                || n.equals("saved")
                || n.contains("сведен")
                || n.equals("qr")
                || n.contains("поделить")
                || n.equals("share");
    }

    private static String fieldSecret(Object config) {
        Class<?> clazz = config.getClass();
        while (clazz != null && clazz != Object.class) {
            Field[] fields = clazz.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                String name = fields[i].getName().toLowerCase(java.util.Locale.ROOT);
                if (!(name.contains("password") || name.contains("preshared") || name.equals("psk") || name.endsWith("psk"))) {
                    continue;
                }
                if (name.contains("allowed") || name.contains("set")) {
                    continue;
                }
                try {
                    fields[i].setAccessible(true);
                    Object value = fields[i].get(config);
                    if (value instanceof String) {
                        String text = unquote((String) value);
                        if (text.length() > 0 && !text.equals("*") && !text.equals("null")) {
                            return text;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            clazz = clazz.getSuperclass();
        }
        return "";
    }

    private static String unquote(String raw) {
        if (raw == null) {
            return "";
        }
        String text = raw.trim();
        if (text.length() >= 2 && text.charAt(0) == '"' && text.charAt(text.length() - 1) == '"') {
            return text.substring(1, text.length() - 1);
        }
        return text;
    }

    private static Object read(Object object, String field) {
        Class<?> clazz = object.getClass();
        while (clazz != null && clazz != Object.class) {
            try {
                Field raw = clazz.getDeclaredField(field);
                raw.setAccessible(true);
                return raw.get(object);
            } catch (Throwable ignored) {
            }
            clazz = clazz.getSuperclass();
        }
        return null;
    }

    private static Activity activityOf(Context context) {
        Tr.attach(context);
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                return (Activity) context;
            }
            context = ((ContextWrapper) context).getBaseContext();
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
