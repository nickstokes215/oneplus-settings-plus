package ru.nickstokes215.settings1plus;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Смотрит уведомления телефонного приложения. Если это пропущенный вызов,
 * сообщает Интерфейсу. Сам звонок не снимает и соединение не рвёт.
 */
public final class CallWatch {

    public static final String ACTION = "ru.nickstokes215.settings1plus.MISSED";
    private static boolean hooked;

    private CallWatch() {
    }

    public static void install(ClassLoader loader) {
        if (hooked) {
            return;
        }
        hooked = true;
        try {
            XposedBridge.hookAllMethods(NotificationManager.class, "notify", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    report(param);
                }
            });
            XposedBridge.hookAllMethods(NotificationManager.class, "notifyAsUser", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    report(param);
                }
            });
            XposedBridge.log("SettingsPlus: телефонные уведомления слушаются");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: телефонные уведомления " + t);
        }
    }

    private static void report(XC_MethodHook.MethodHookParam param) {
        Notification note = null;
        Context ctx = null;
        if (param.thisObject instanceof NotificationManager) {
            // Контекст наружу не отдаётся. Берём из аргументов, если он там есть.
        }
        if (param.args != null) {
            for (int i = 0; i < param.args.length; i++) {
                if (param.args[i] instanceof Notification) {
                    note = (Notification) param.args[i];
                } else if (param.args[i] instanceof Context) {
                    ctx = (Context) param.args[i];
                }
            }
        }
        if (note == null || !missed(note)) {
            return;
        }
        if (ctx == null && param.thisObject instanceof NotificationManager) {
            try {
                Object c = param.thisObject.getClass().getMethod("getContext").invoke(param.thisObject);
                // у NotificationManager такого метода нет
            } catch (Throwable ignored) {
            }
        }
        Context from = ctx;
        if (from == null) {
            try {
                Class<?> at = Class.forName("android.app.ActivityThread");
                Object app = at.getMethod("currentApplication").invoke(null);
                if (app instanceof Context) {
                    from = (Context) app;
                }
            } catch (Throwable ignored) {
            }
        }
        if (from == null) {
            return;
        }
        try {
            Intent intent = new Intent(ACTION);
            intent.setPackage("com.android.systemui");
            intent.putExtra("on", "1");
            from.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
    }

    private static boolean missed(Notification note) {
        if (Notification.CATEGORY_MISSED_CALL.equals(note.category)) {
            return true;
        }
        String channel = note.getChannelId() == null ? "" : note.getChannelId().toLowerCase(java.util.Locale.ROOT);
        if (channel.contains("missed")) {
            return true;
        }
        if (note.extras == null) {
            return false;
        }
        CharSequence title = note.extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = note.extras.getCharSequence(Notification.EXTRA_TEXT);
        String blob = ((title == null ? "" : title) + " " + (text == null ? "" : text)).toLowerCase(java.util.Locale.ROOT);
        return blob.contains("пропущ") || blob.contains("missed call");
    }
}
