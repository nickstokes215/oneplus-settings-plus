package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;

/** Выбранные пакеты. Читает и экран модуля, и хук в Настройках. */
public final class TargetStore {

    public static final String PACKAGE = "ru.nickstokes215.settings1plus";
    public static final String PREF = "targets";
    public static final String AUTH = "ru.nickstokes215.settings1plus.prefs";

    public static final String KEY_SUPER = "pkg_superuser";
    public static final String KEY_XPOSED = "pkg_xposed";

    private TargetStore() {
    }

    public static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static String get(Context context, String key, String fallback) {
        String value = prefs(context).getString(key, null);
        if (value == null || value.length() == 0) {
            return fallback;
        }
        return value;
    }

    public static void put(Context context, String key, String packageName) {
        prefs(context).edit().putString(key, packageName).commit();
        expose(context);
    }

    public static void clear(Context context, String key) {
        prefs(context).edit().remove(key).commit();
        expose(context);
    }

    /** Чтобы XSharedPreferences в чужом процессе смог прочитать файл. */
    public static void expose(Context context) {
        try {
            File dir = new File(context.getApplicationInfo().dataDir, "shared_prefs");
            File xml = new File(dir, PREF + ".xml");
            dir.setExecutable(true, false);
            dir.setReadable(true, false);
            xml.setReadable(true, false);
        } catch (Throwable ignored) {
        }
    }
}
