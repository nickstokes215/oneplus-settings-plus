package ru.nickstokes215.settings1plus;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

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
            XposedBridge.hookAllMethods(NotificationManager.class, "cancel", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    cleared();
                }
            });
            XposedBridge.hookAllMethods(NotificationManager.class, "cancelAsUser", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    cleared();
                }
            });
            XposedBridge.hookAllMethods(NotificationManager.class, "cancelAll", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    cleared();
                }
            });
            XposedBridge.hookAllMethods(ContentResolver.class, "insert", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    inserted(param);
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

    /** Снятие уведомления телефона. Интерфейс гасит кольцо, если пропущенного в статус-баре больше нет. */
    private static void cleared() {
        if (!dialerProcess()) {
            return;
        }
        Context from = app();
        if (from == null) {
            return;
        }
        try {
            Intent intent = new Intent(ACTION);
            intent.setPackage("com.android.systemui");
            intent.putExtra("on", "0");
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
        if (note.extras == null && note.tickerText == null) {
            boolean ongoing = (note.flags & Notification.FLAG_ONGOING_EVENT) != 0
                    || Notification.CATEGORY_CALL.equals(note.category);
            return dialerProcess() && !ongoing;
        }
        CharSequence title = note.extras == null ? null : note.extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = note.extras == null ? null : note.extras.getCharSequence(Notification.EXTRA_TEXT);
        String blob = ((title == null ? "" : title) + " " + (text == null ? "" : text)).toLowerCase(java.util.Locale.ROOT);
        if (note.tickerText != null) {
            blob = blob + " " + note.tickerText.toString().toLowerCase(java.util.Locale.ROOT);
        }
        if (blob.contains("пропущ") || blob.contains("missed")) {
            return true;
        }
        boolean ongoing = (note.flags & Notification.FLAG_ONGOING_EVENT) != 0
                || Notification.CATEGORY_CALL.equals(note.category);
        return dialerProcess() && !ongoing;
    }

    /** Запись пропущенного в журнал. Уведомление телефона иногда без слова «пропущенный». */
    private static void inserted(XC_MethodHook.MethodHookParam param) {
        if (param.args == null || param.args.length < 2) {
            return;
        }
        if (!(param.args[0] instanceof Uri) || !(param.args[1] instanceof ContentValues)) {
            return;
        }
        Uri uri = (Uri) param.args[0];
        if (uri == null || uri.toString().toLowerCase(java.util.Locale.ROOT).indexOf("calls") < 0) {
            return;
        }
        Integer type = ((ContentValues) param.args[1]).getAsInteger("type");
        if (type == null || type.intValue() != 3) {
            return;
        }
        Context from = app();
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

    private static boolean dialerProcess() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object pkg = at.getMethod("currentPackageName").invoke(null);
            if (!(pkg instanceof String)) {
                return false;
            }
            String name = ((String) pkg).toLowerCase(java.util.Locale.ROOT);
            return name.contains("dialer") || name.contains("telecom") || name.contains("incall")
                    || name.equals("com.android.phone") || name.contains("contacts");
        } catch (Throwable t) {
            return false;
        }
    }

    private static Context app() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object application = at.getMethod("currentApplication").invoke(null);
            if (application instanceof Context) {
                return (Context) application;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
