package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.widget.Toast;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Строка «Пароль» на экране «Об этой сети».
 * Пароль читается из сохранённой конфигурации этого телефона, в журнал не пишется.
 */
public final class WifiPass {

    private static final String KEY = "settings_plus_wifi_pass";

    private WifiPass() {
    }

    public static boolean owns(Context context) {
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
        if (root == null || context == null || !owns(context)) {
            return;
        }
        try {
            MainHook.markApplying(true);
            String secret = secretOf(context);
            Object host = hostFor(root);
            if (host == null) {
                host = root;
            }
            Object pref = call(host, "findPreference", KEY);
            if (pref == null) {
                Object screen = call(root, "findPreference", KEY);
                pref = screen;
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
                call(pref, "setOrder", Integer.valueOf(-50));
                call(host, "addPreference", pref);
            }
            call(pref, "setTitle", "Пароль");
            call(pref, "setSummary", secret);
            try {
                ClassLoader loader = pref.getClass().getClassLoader();
                call(pref, "setOnPreferenceClickListener", copyClick(loader, secret));
            } catch (Throwable ignored) {
            }
            call(host, "notifyHierarchyChanged");
            XposedBridge.log("SettingsPlus: на экране сети показан пароль сохранённой конфигурации");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: пароль сети не показался");
            XposedBridge.log(t);
        } finally {
            MainHook.markApplying(false);
        }
    }

    private static Object hostFor(Object root) {
        Object found = findByTitle(root, "уровень сигнала", 0);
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
        String[] names = {
                "com.coui.appcompat.preference.COUIJumpPreference",
                "com.coui.appcompat.preference.COUIPreference",
                "androidx.preference.Preference"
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

    private static String secretOf(Context context) {
        Activity activity = activityOf(context);
        String fromPage = activity == null ? "" : fromPage(activity);
        if (fromPage.length() > 0) {
            return fromPage;
        }
        String ssid = activity == null ? "" : ssidHint(activity);
        String fromList = fromSaved(context, ssid);
        if (fromList.length() > 0) {
            return fromList;
        }
        if (ssid.length() == 0) {
            return "Пароль не найден. Открой свойства уже сохранённой сети.";
        }
        return "Для «" + ssid + "» пароль в сохранённых сетях не нашёлся.";
    }

    private static String fromPage(Activity activity) {
        ArrayList<Object> bag = new ArrayList<>();
        collectFragments(activity, bag);
        for (int i = 0; i < bag.size(); i++) {
            String found = dig(bag.get(i), 0);
            if (found.length() > 0) {
                return found;
            }
        }
        Class<?> clazz = activity.getClass();
        while (clazz != null && clazz != Object.class) {
            Field[] fields = clazz.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                try {
                    fields[i].setAccessible(true);
                    Object value = fields[i].get(activity);
                    if (value == null) {
                        continue;
                    }
                    String name = value.getClass().getName();
                    if (!name.contains("Wifi") && !name.contains("AccessPoint")) {
                        continue;
                    }
                    String found = dig(value, 1);
                    if (found.length() > 0) {
                        return found;
                    }
                } catch (Throwable ignored) {
                }
            }
            clazz = clazz.getSuperclass();
        }
        return "";
    }

    private static void collectFragments(Activity activity, ArrayList<Object> bag) {
        String[] methods = {"getSupportFragmentManager", "getFragmentManager"};
        for (int i = 0; i < methods.length; i++) {
            try {
                Object manager = XposedHelpers.callMethod(activity, methods[i]);
                Object raw = XposedHelpers.callMethod(manager, "getFragments");
                if (!(raw instanceof List)) {
                    continue;
                }
                List<?> list = (List<?>) raw;
                for (int n = 0; n < list.size(); n++) {
                    if (list.get(n) != null) {
                        bag.add(list.get(n));
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static String dig(Object object, int depth) {
        if (object == null || depth > 3) {
            return "";
        }
        String type = object.getClass().getName();
        if (type.contains("WifiConfiguration")) {
            return fromConfig(object);
        }
        if (depth > 0 && (type.startsWith("java.") || type.startsWith("android.view.") || type.startsWith("android.widget."))) {
            return "";
        }
        Class<?> clazz = object.getClass();
        while (clazz != null && clazz != Object.class) {
            Field[] fields = clazz.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                try {
                    fields[i].setAccessible(true);
                    Object value = fields[i].get(object);
                    if (value == null) {
                        continue;
                    }
                    String name = value.getClass().getName();
                    if (name.contains("WifiConfiguration")) {
                        String secret = fromConfig(value);
                        if (secret.length() > 0) {
                            return secret;
                        }
                    }
                    if (name.contains("WifiEntry") || name.contains("AccessPoint")) {
                        Object config = call(value, "getWifiConfiguration");
                        if (config != null) {
                            String secret = fromConfig(config);
                            if (secret.length() > 0) {
                                return secret;
                            }
                        }
                        String direct = unquote(stringOf(call(value, "getPassword")));
                        if (direct.length() == 0) {
                            direct = unquote(stringOf(call(value, "getPsk")));
                        }
                        if (direct.length() > 0 && !direct.equals("null")) {
                            return direct;
                        }
                    }
                    if (depth < 2 && !name.startsWith("java.") && !name.startsWith("android.")) {
                        String nested = dig(value, depth + 1);
                        if (nested.length() > 0) {
                            return nested;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            clazz = clazz.getSuperclass();
        }
        return "";
    }

    private static String fromConfig(Object config) {
        String psk = unquote(stringOf(read(config, "preSharedKey")));
        if (psk.length() > 0 && !psk.equals("*") && !psk.equals("null")) {
            return psk;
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
            return "У этой сети пароля нет.";
        }
        return "";
    }

    private static String fromSaved(Context context, String ssid) {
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

    private static String ssidHint(Activity activity) {
        try {
            Intent intent = activity.getIntent();
            if (intent != null && intent.getExtras() != null) {
                for (String key : intent.getExtras().keySet()) {
                    Object value = intent.getExtras().get(key);
                    if (!(value instanceof String)) {
                        continue;
                    }
                    String text = unquote((String) value).trim();
                    if (text.length() == 0 || text.length() > 32 || text.contains(" ")) {
                        continue;
                    }
                    String low = key.toLowerCase(java.util.Locale.ROOT);
                    if (low.contains("ssid") || low.contains("wifi")) {
                        return text;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Object wm = activity.getSystemService(Context.WIFI_SERVICE);
            Object info = XposedHelpers.callMethod(wm, "getConnectionInfo");
            String ssid = unquote(stringOf(call(info, "getSSID")));
            if (ssid.length() > 0 && !ssid.equals("<unknown ssid>") && !ssid.equals("0x")) {
                return ssid;
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static Object copyClick(ClassLoader loader, String secret) {
        Class<?> clazz;
        try {
            clazz = XposedHelpers.findClass("androidx.preference.Preference$OnPreferenceClickListener", loader);
        } catch (Throwable t) {
            clazz = XposedHelpers.findClass("android.support.v7.preference.Preference$OnPreferenceClickListener", loader);
        }
        final String text = secret;
        return Proxy.newProxyInstance(loader, new Class[] {clazz}, (proxy, method, args) -> {
            if (!"onPreferenceClick".equals(method.getName()) || args == null || args.length == 0) {
                return Boolean.FALSE;
            }
            if (text.startsWith("У этой") || text.startsWith("Пароль не") || text.startsWith("Для «")) {
                return Boolean.TRUE;
            }
            Context context = (Context) call(args[0], "getContext");
            if (context == null) {
                return Boolean.TRUE;
            }
            try {
                ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText("wifi", text));
                Toast.makeText(context, "Пароль скопирован", Toast.LENGTH_SHORT).show();
            } catch (Throwable t) {
                Toast.makeText(context, "Скопировать не вышло", Toast.LENGTH_SHORT).show();
            }
            return Boolean.TRUE;
        });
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
