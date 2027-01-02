package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Три уровня: блок записи в system_server и клиентах Google, автоклик «Отклонить»,
 * отдельный спуф чтения для чужих приложений. Ошибка хука не должна ронять процесс.
 */
public final class PlayProtectHook {

    private static final Uri URI = Uri.parse("content://ru.nickstokes215.settings1plus.prefs");
    private static final String[] WRITE = {
            "putString", "putInt", "putLong", "putStringForUser", "putIntForUser", "putLongForUser"
    };
    private static final String[] READ = {
            "getString", "getInt", "getLong", "getStringForUser", "getIntForUser", "getLongForUser"
    };
    private static long flagsAt;
    private static boolean hold;
    private static boolean stealth;
    private static long testUntil;
    private static boolean hookedUi;
    private static boolean hookedWrite;
    private static boolean hookedRead;
    private static Activity last;
    private static long lastClick;

    private PlayProtectHook() {
    }

    public static void install(XC_LoadPackage.LoadPackageParam lp) {
        if (lp == null || lp.packageName == null) {
            return;
        }
        String pkg = lp.packageName;
        boolean google = "android".equals(pkg)
                || PlayProtect.PKG_VENDING.equals(pkg)
                || PlayProtect.PKG_GMS.equals(pkg)
                || "com.google.android.packageinstaller".equals(pkg)
                || "com.android.packageinstaller".equals(pkg)
                || "com.oplus.appdetail".equals(pkg);
        if (google) {
            hookWrite(lp.classLoader, pkg);
            if ("android".equals(pkg)) {
                hookProvider(lp.classLoader);
            }
            if (!"android".equals(pkg)) {
                hookUi(lp.classLoader, pkg);
            }
            if (PlayProtect.PKG_GMS.equals(pkg)) {
                trySafety(lp.classLoader);
            }
            XposedBridge.log("SettingsPlus: Play Защита слушает " + pkg);
            return;
        }
        if ("ru.nickstokes215.settings1plus".equals(pkg)) {
            return;
        }
        hookRead(lp.classLoader, pkg);
    }

    private static void hookWrite(ClassLoader cl, String pkg) {
        if (hookedWrite && !"android".equals(pkg)) {
            // У каждого процесса свой classloader, флаг процесса один на VM.
        }
        try {
            Class<?> global = XposedHelpers.findClass("android.provider.Settings$Global", cl);
            for (int i = 0; i < WRITE.length; i++) {
                final String pkgName = pkg;
                final String method = WRITE[i];
                try {
                    XposedBridge.hookAllMethods(global, method, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            rewrite(param, pkgName);
                        }
                    });
                } catch (Throwable t) {
                    XposedBridge.log("SettingsPlus: Play Защита метод " + method + " нет " + pkg);
                }
            }
            hookedWrite = true;
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: Play Защита запись не встала " + pkg + " " + t.getClass().getSimpleName());
        }
        try {
            XposedHelpers.findClass("android.app.Application", cl);
            XposedBridge.hookAllMethods(Application.class, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof Application) {
                        Application app = (Application) param.thisObject;
                        if (pkg.equals(app.getPackageName())) {
                            ping(app, pkg);
                            listen(app, pkg);
                        }
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void rewrite(XC_MethodHook.MethodHookParam param, String pkg) {
        try {
            if (param.args == null) {
                return;
            }
            int keyAt = -1;
            String key = null;
            for (int i = 0; i < param.args.length; i++) {
                if (param.args[i] instanceof String && ownKey((String) param.args[i])) {
                    key = (String) param.args[i];
                    keyAt = i;
                    break;
                }
            }
            if (key == null || keyAt < 0 || keyAt + 1 >= param.args.length) {
                return;
            }
            Context ctx = context();
            refresh(ctx, false);
            if (!hold || testNow()) {
                return;
            }
            refresh(ctx, true);
            if (!hold || testNow()) {
                return;
            }
            String want = want(key);
            Object now = param.args[keyAt + 1];
            String seen = now == null ? "" : String.valueOf(now);
            if (want.equals(seen)) {
                return;
            }
            if (now instanceof Integer) {
                param.args[keyAt + 1] = Integer.valueOf(Integer.parseInt(want));
            } else if (now instanceof Long) {
                param.args[keyAt + 1] = Long.valueOf(Long.parseLong(want));
            } else {
                param.args[keyAt + 1] = want;
            }
            tell(ctx, "block", "блок " + key + " от " + pkg + ": было " + seen + ", стало " + want);
        } catch (Throwable ignored) {
        }
    }

    private static void hookRead(ClassLoader cl, String pkg) {
        if (hookedRead) {
            return;
        }
        try {
            Class<?> global = XposedHelpers.findClass("android.provider.Settings$Global", cl);
            for (int i = 0; i < READ.length; i++) {
                final String pkgName = pkg;
                XposedBridge.hookAllMethods(global, READ[i], new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        spoof(param, pkgName);
                    }
                });
            }
            hookedRead = true;
        } catch (Throwable ignored) {
        }
    }

    private static void spoof(XC_MethodHook.MethodHookParam param, String pkg) {
        try {
            if (param.args == null) {
                return;
            }
            String key = null;
            for (int i = 0; i < param.args.length; i++) {
                if (param.args[i] instanceof String && ownKey((String) param.args[i])) {
                    key = (String) param.args[i];
                    break;
                }
            }
            if (key == null) {
                return;
            }
            Context ctx = context();
            refresh(ctx, false);
            if (!stealth || testNow()) {
                return;
            }
            Object result = param.getResult();
            if (result instanceof Integer) {
                if (((Integer) result).intValue() == 1 && !"package_verifier_user_consent".equals(key)) {
                    return;
                }
                if ("package_verifier_user_consent".equals(key) && ((Integer) result).intValue() == 1) {
                    return;
                }
                param.setResult(Integer.valueOf(1));
            } else if (result instanceof Long) {
                param.setResult(Long.valueOf(1L));
            } else if (result instanceof String || result == null) {
                if ("1".equals(result)) {
                    return;
                }
                param.setResult("1");
            } else {
                return;
            }
            tell(ctx, "spoof", "чтение " + key + " для " + pkg + " отдано как включено");
        } catch (Throwable ignored) {
        }
    }

    private static void hookUi(ClassLoader cl, String pkg) {
        if (hookedUi) {
            return;
        }
        hookedUi = true;
        try {
            XposedBridge.hookAllMethods(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof Activity)) {
                        return;
                    }
                    Activity activity = (Activity) param.thisObject;
                    if (!pkg.equals(activity.getPackageName())) {
                        return;
                    }
                    last = activity;
                    View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
                    if (decor != null) {
                        decor.postDelayed(() -> consider(decor, activity.getClass().getName(), true), 140L);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: Play Защита окно не встало " + t.getClass().getSimpleName());
        }
        try {
            XposedBridge.hookAllMethods(Dialog.class, "show", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof Dialog)) {
                        return;
                    }
                    Dialog dialog = (Dialog) param.thisObject;
                    if (dialog.getWindow() == null) {
                        return;
                    }
                    View decor = dialog.getWindow().getDecorView();
                    String name = dialog.getContext() == null ? "dialog" : dialog.getContext().getClass().getName();
                    decor.postDelayed(() -> consider(decor, name, true), 140L);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void listen(Application app, String pkg) {
        try {
            BroadcastReceiver recv = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    Activity activity = last;
                    if (activity == null || activity.isFinishing()) {
                        tell(context, "synth", pkg + ": хук жив, окна на экране нет");
                        return;
                    }
                    View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
                    if (decor == null) {
                        tell(context, "synth", pkg + ": хук жив, декора нет");
                        return;
                    }
                    consider(decor, activity.getClass().getName(), false);
                }
            };
            IntentFilter filter = new IntentFilter(PlayProtect.ACTION_SYNTH);
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(recv, filter, Context.RECEIVER_EXPORTED);
            } else {
                app.registerReceiver(recv, filter);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void consider(View root, String where, boolean click) {
        try {
            ArrayList<TextView> texts = new ArrayList<TextView>();
            walk(root, texts);
            boolean protect = false;
            StringBuilder found = new StringBuilder();
            TextView decline = null;
            for (int i = 0; i < texts.size(); i++) {
                CharSequence raw = texts.get(i).getText();
                String text = raw == null ? "" : raw.toString().trim();
                if (text.length() == 0) {
                    continue;
                }
                String low = text.toLowerCase(Locale.US);
                if (found.length() < 240) {
                    if (found.length() > 0) {
                        found.append(" | ");
                    }
                    found.append(text.length() > 40 ? text.substring(0, 40) : text);
                }
                if (low.contains("play protect") || low.contains("play защит")) {
                    protect = true;
                }
                if (decline == null && (low.contains("decline") || low.contains("отклон")
                        || low.contains("не включать") || "no".equals(low))) {
                    decline = texts.get(i);
                }
            }
            Context ctx = context();
            if (!protect) {
                if (!click) {
                    tell(ctx, "synth", where + " без окна Play Защиты. Тексты: " + found);
                }
                return;
            }
            if (!click) {
                tell(ctx, "synth", where + " окно найдено. Кнопка отказа: "
                        + (decline == null ? "нет" : decline.getText()) + ". Тексты: " + found);
                return;
            }
            long now = android.os.SystemClock.uptimeMillis();
            if (now - lastClick < 2500L) {
                return;
            }
            if (decline == null) {
                tell(ctx, "click", where + " окно есть, кнопку «Отклонить» не нашёл. Тексты: " + found);
                return;
            }
            lastClick = now;
            boolean ok = decline.performClick();
            tell(ctx, "click", where + " нажал «" + decline.getText() + "» результат " + ok);
        } catch (Throwable ignored) {
        }
    }

    private static void walk(View view, ArrayList<TextView> texts) {
        if (view instanceof TextView) {
            texts.add((TextView) view);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                walk(group.getChildAt(i), texts);
            }
        }
    }

    private static boolean ownKey(String name) {
        for (int i = 0; i < PlayProtect.KEYS.length; i++) {
            if (PlayProtect.KEYS[i].equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static String want(String key) {
        return "package_verifier_user_consent".equals(key) ? "-1" : "0";
    }

    private static boolean testNow() {
        return testUntil > System.currentTimeMillis();
    }

    private static void refresh(Context ctx, boolean force) {
        long now = android.os.SystemClock.uptimeMillis();
        if (!force && (ctx == null || (flagsAt != 0L && now - flagsAt < 1000L))) {
            return;
        }
        if (ctx == null) {
            return;
        }
        flagsAt = now;
        try {
            Bundle bundle = ctx.getContentResolver().call(URI, "play_flags", null, null);
            if (bundle == null) {
                return;
            }
            hold = "1".equals(bundle.getString("hold"));
            stealth = "1".equals(bundle.getString("stealth"));
            try {
                testUntil = Long.parseLong(bundle.getString("test", "0"));
            } catch (Throwable ignored) {
                testUntil = 0L;
            }
        } catch (Throwable ignored) {
        }
    }

    private static void ping(Context ctx, String pkg) {
        try {
            Bundle extra = new Bundle();
            extra.putString("pkg", pkg);
            ctx.getContentResolver().call(URI, "play_ping", null, extra);
        } catch (Throwable ignored) {
        }
    }

    private static long lastTell;

    private static void tell(Context ctx, String kind, String text) {
        if ("spoof".equals(kind)) {
            long now = android.os.SystemClock.uptimeMillis();
            if (now - lastTell < 20000L) {
                return;
            }
            lastTell = now;
        }
        if (ctx == null) {
            XposedBridge.log("SettingsPlus: Play Защита " + text);
            return;
        }
        try {
            Bundle extra = new Bundle();
            extra.putString("kind", kind);
            extra.putString("text", text);
            ctx.getContentResolver().call(URI, "play_event", null, extra);
        } catch (Throwable ignored) {
            XposedBridge.log("SettingsPlus: Play Защита " + text);
        }
    }

    private static Context context() {
        try {
            Object value = Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
            if (value instanceof Context) {
                return (Context) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Класс часто обфусцирован. Нет метода — только строка в лог, процесс не роняем. */
    private static void trySafety(ClassLoader cl) {
        String[] names = new String[] {
                "com.google.android.gms.safetynet.SafetyNetClient",
                "com.google.android.gms.safetynet.SafetyNet"
        };
        for (int i = 0; i < names.length; i++) {
            try {
                Class<?> type = XposedHelpers.findClass(names[i], cl);
                XposedBridge.hookAllMethods(type, "isVerifyAppsEnabled", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            refresh(context(), false);
                            if (!stealth || testNow()) {
                                return;
                            }
                            if (param.getResult() instanceof Boolean) {
                                param.setResult(Boolean.TRUE);
                                tell(context(), "spoof", "isVerifyAppsEnabled отдано как true");
                            } else {
                                XposedBridge.log("SettingsPlus: Play Защита isVerifyAppsEnabled не boolean, не подменяю");
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                });
                XposedBridge.log("SettingsPlus: Play Защита isVerifyAppsEnabled найден " + names[i]);
                return;
            } catch (Throwable t) {
                XposedBridge.log("SettingsPlus: Play Защита isVerifyAppsEnabled нет "
                        + names[i] + " " + t.getClass().getSimpleName());
            }
        }
    }

    private static void hookProvider(ClassLoader cl) {
        try {
            Class<?> type = XposedHelpers.findClass("com.android.providers.settings.SettingsProvider", cl);
            XposedBridge.hookAllMethods(type, "call", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    scrubCall(param);
                }
            });
            XposedBridge.log("SettingsPlus: Play Защита SettingsProvider.call");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: Play Защита SettingsProvider нет " + t.getClass().getSimpleName());
        }
    }

    private static void scrubCall(XC_MethodHook.MethodHookParam param) {
        try {
            if (param.args == null || param.args.length < 2 || !(param.args[1] instanceof String)) {
                return;
            }
            String key = (String) param.args[1];
            if (!ownKey(key)) {
                return;
            }
            Context ctx = context();
            refresh(ctx, false);
            if (!hold || testNow()) {
                return;
            }
            refresh(ctx, true);
            if (!hold || testNow()) {
                return;
            }
            if (param.args.length < 3 || !(param.args[2] instanceof Bundle)) {
                return;
            }
            Bundle bundle = (Bundle) param.args[2];
            String want = want(key);
            Object now = bundle.containsKey("value") ? bundle.get("value") : null;
            String seen = now == null ? "" : String.valueOf(now);
            if (want.equals(seen)) {
                return;
            }
            if (now instanceof Integer) {
                bundle.putInt("value", Integer.parseInt(want));
            } else if (now instanceof Long) {
                bundle.putLong("value", Long.parseLong(want));
            } else {
                bundle.putString("value", want);
            }
            tell(ctx, "block", "блок provider " + key + ": было " + seen + ", стало " + want);
        } catch (Throwable ignored) {
        }
    }
}
