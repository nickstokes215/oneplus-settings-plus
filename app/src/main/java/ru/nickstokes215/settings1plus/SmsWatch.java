package ru.nickstokes215.settings1plus;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Снятие уведомления в приложении сообщений гасит кольцо SMS.
 * Само сообщение не удаляется.
 */
public final class SmsWatch {

    public static final String ACTION = "ru.nickstokes215.settings1plus.SMS";
    private static boolean hooked;

    private SmsWatch() {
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
                    Notification note = notification(param);
                    if (note != null && message(note)) {
                        send(true);
                    }
                }
            });
            XposedBridge.hookAllMethods(NotificationManager.class, "notifyAsUser", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Notification note = notification(param);
                    if (note != null && message(note)) {
                        send(true);
                    }
                }
            });
            XposedBridge.hookAllMethods(NotificationManager.class, "cancel", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (messagesProcess()) {
                        send(false);
                    }
                }
            });
            XposedBridge.hookAllMethods(NotificationManager.class, "cancelAsUser", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (messagesProcess()) {
                        send(false);
                    }
                }
            });
            XposedBridge.hookAllMethods(NotificationManager.class, "cancelAll", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (messagesProcess()) {
                        send(false);
                    }
                }
            });
            XposedBridge.hookAllMethods(android.content.ContentResolver.class, "update", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (markedRead(param)) {
                        send(false);
                    }
                }
            });
            XposedBridge.log("SettingsPlus: уведомления SMS слушаются");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: уведомления SMS " + t);
        }
    }

    private static Notification notification(XC_MethodHook.MethodHookParam param) {
        if (param.args == null) {
            return null;
        }
        for (int i = 0; i < param.args.length; i++) {
            if (param.args[i] instanceof Notification) {
                return (Notification) param.args[i];
            }
        }
        return null;
    }

    /** Приложение сообщений записало read=1. Кольцо гаснет, даже если плашка ещё висит. */
    private static boolean markedRead(XC_MethodHook.MethodHookParam param) {
        if (!messagesProcess() || param.args == null || param.args.length < 2) {
            return false;
        }
        if (!(param.args[0] instanceof android.net.Uri) || !(param.args[1] instanceof android.content.ContentValues)) {
            return false;
        }
        String uri = param.args[0].toString().toLowerCase(java.util.Locale.ROOT);
        if (!uri.contains("sms") && !uri.contains("mms")) {
            return false;
        }
        Integer read = ((android.content.ContentValues) param.args[1]).getAsInteger("read");
        return read != null && read.intValue() == 1;
    }

    private static boolean message(Notification note) {
        if (Notification.CATEGORY_MESSAGE.equals(note.category)) {
            return true;
        }
        String channel = note.getChannelId() == null ? "" : note.getChannelId().toLowerCase(java.util.Locale.ROOT);
        return channel.contains("sms") || channel.contains("mms") || channel.contains("message");
    }

    private static void send(boolean on) {
        Context from = app();
        if (from == null) {
            return;
        }
        try {
            Intent intent = new Intent(ACTION);
            intent.setPackage("com.android.systemui");
            intent.putExtra("on", on ? "1" : "0");
            from.sendBroadcast(intent);
            Intent oplus = new Intent(ACTION);
            oplus.setPackage("com.oplus.systemui");
            oplus.putExtra("on", on ? "1" : "0");
            from.sendBroadcast(oplus);
        } catch (Throwable ignored) {
        }
    }

    private static boolean messagesProcess() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object pkg = at.getMethod("currentPackageName").invoke(null);
            if (!(pkg instanceof String)) {
                return false;
            }
            String name = ((String) pkg).toLowerCase(java.util.Locale.ROOT);
            return name.contains("messaging") || name.contains("mms") || name.contains("messages");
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
