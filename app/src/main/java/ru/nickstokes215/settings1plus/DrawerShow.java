package ru.nickstokes215.settings1plus;

import android.content.ComponentName;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Меню OxygenOS может выкинуть пакет, который раньше ставился без значка.
 * Если фильтр спрашивает про наш пакет, отвечаем «показать».
 */
public final class DrawerShow {

    private static final String PKG = "ru.nickstokes215.settings1plus";

    private DrawerShow() {
    }

    public static void install(ClassLoader loader) {
        String[] names = {
                "com.android.launcher3.AppFilter",
                "com.android.launcher3.OplusAppFilter",
                "com.android.launcher.filter.AppFilter",
                "com.oplus.launcher.AppFilter",
                "com.android.launcher3.allapps.OplusLauncherAppFilter"
        };
        for (int i = 0; i < names.length; i++) {
            hookFilter(loader, names[i]);
        }
    }

    private static void hookFilter(ClassLoader loader, String name) {
        try {
            Class<?> type = XposedHelpers.findClass(name, loader);
            XposedBridge.hookAllMethods(type, "shouldShowApp", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (ours(param.args)) {
                        param.setResult(Boolean.TRUE);
                    }
                }
            });
            XposedBridge.log("SettingsPlus: фильтр меню " + name);
        } catch (Throwable ignored) {
        }
    }

    private static boolean ours(Object[] args) {
        if (args == null) {
            return false;
        }
        for (int i = 0; i < args.length; i++) {
            Object arg = args[i];
            if (arg instanceof ComponentName) {
                if (PKG.equals(((ComponentName) arg).getPackageName())) {
                    return true;
                }
            } else if (arg instanceof String && PKG.equals(arg)) {
                return true;
            }
        }
        return false;
    }
}
