package ru.nickstokes215.settings1plus;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Непрочитанное письмо в Gmail или ProfiMail Go зажигает пурпурное кольцо на AOD.
 * Само письмо не удаляется и не помечается прочитанным.
 */
public final class MailWatch {

    public static final String ACTION = "ru.nickstokes215.settings1plus.MAIL";
    private static boolean hooked;

    private MailWatch() {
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
                    if (note != null && mail(note)) {
                        send(true);
                    }
                }
            });
            XposedBridge.hookAllMethods(NotificationManager.class, "notifyAsUser", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Notification note = notification(param);
                    if (note != null && mail(note)) {
                        send(true);
                    }
                }
            });
            XposedBridge.hookAllMethods(NotificationManager.class, "cancel", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (mailProcess()) {
                        send(false);
                    }
                }
            });
            XposedBridge.hookAllMethods(NotificationManager.class, "cancelAsUser", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (mailProcess()) {
                        send(false);
                    }
                }
            });
            XposedBridge.hookAllMethods(NotificationManager.class, "cancelAll", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (mailProcess()) {
                        send(false);
                    }
                }
            });
            XposedBridge.log("SettingsPlus: почта слушается");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: почта " + t);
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

    private static boolean mail(Notification note) {
        if ((note.flags & Notification.FLAG_ONGOING_EVENT) != 0) {
            return false;
        }
        if (Notification.CATEGORY_EMAIL.equals(note.category)
                || Notification.CATEGORY_MESSAGE.equals(note.category)) {
            return true;
        }
        String channel = note.getChannelId() == null ? "" : note.getChannelId().toLowerCase(java.util.Locale.ROOT);
        return channel.contains("mail") || channel.contains("email") || channel.contains("inbox");
    }

    private static void send(boolean on) {
        Context from = app();
        if (from == null) {
            return;
        }
        String pkg;
        try {
            pkg = from.getPackageName();
        } catch (Throwable t) {
            return;
        }
        try {
            Intent intent = new Intent(ACTION);
            intent.setPackage("com.android.systemui");
            intent.putExtra("on", on ? "1" : "0");
            intent.putExtra("pkg", pkg);
            from.sendBroadcast(intent);
            Intent oplus = new Intent(ACTION);
            oplus.setPackage("com.oplus.systemui");
            oplus.putExtra("on", on ? "1" : "0");
            oplus.putExtra("pkg", pkg);
            from.sendBroadcast(oplus);
        } catch (Throwable ignored) {
        }
    }

    private static boolean mailProcess() {
        String name = pkgName();
        return "com.google.android.gm".equals(name) || "com.lonelycatgames.PM".equals(name);
    }

    private static String pkgName() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object pkg = at.getMethod("currentPackageName").invoke(null);
            if (pkg instanceof String) {
                return (String) pkg;
            }
        } catch (Throwable ignored) {
        }
        return "";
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
