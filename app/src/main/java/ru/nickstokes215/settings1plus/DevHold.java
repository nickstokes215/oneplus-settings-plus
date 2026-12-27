package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.provider.Settings;

import java.io.OutputStream;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Три пункта «Для разработчиков», которые прошивка гасит на перезагрузке.
 * Пишем их заново: из процесса Настроек и Интерфейса, и из root после загрузки.
 * Тёмная тема экрана (ui_night_mode) здесь не трогается. Это другое свойство.
 */
public final class DevHold {

    private static boolean hooked;
    private static Object xprefs;
    private static long xprefsAt;

    private DevHold() {
    }

    public static void install(ClassLoader loader) {
        if (hooked) {
            return;
        }
        hooked = true;
        try {
            Class<?> app = XposedHelpers.findClass("android.app.Application", loader);
            XposedBridge.hookAllMethods(app, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Context ctx = (Context) param.thisObject;
                    applyDirect(ctx);
                    // Wi-Fi иногда поднимается позже процесса. Второй проход добивает журнал.
                    new android.os.Handler(ctx.getMainLooper()).postDelayed(() -> applyDirect(ctx), 12000L);
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: разработчик " + t);
        }
    }

    /** Из процесса, у которого есть право писать системные настройки. Ошибку не прячем в успех. */
    public static void applyDirect(Context ctx) {
        if (ctx == null) {
            return;
        }
        boolean wifi = "1".equals(flag("dev_wifi", "0"));
        boolean msaa = "1".equals(flag("dev_msaa", "0"));
        boolean dark = "1".equals(flag("dev_dark", "0"));
        boolean touches = "1".equals(flag("dev_touches", "0"));
        boolean pointer = "1".equals(flag("dev_pointer", "0"));
        boolean layout = "1".equals(flag("dev_layout", "0"));
        boolean over = "1".equals(flag("dev_overdraw", "0"));
        boolean layers = "1".equals(flag("dev_layers", "0"));
        boolean scan = "1".equals(flag("dev_scan", "0"));
        boolean overlays = "1".equals(flag("dev_overlays", "0"));
        boolean hz = "1".equals(flag("dev_120", "0"));
        boolean rate = "1".equals(flag("dev_hz", "0"));
        try {
            Settings.Global.putInt(ctx.getContentResolver(), "wifi_verbose_logging_enabled", wifi ? 1 : 0);
            Settings.Global.putInt(ctx.getContentResolver(), "wifi_scan_throttle_enabled", scan ? 0 : 1);
        } catch (Throwable ignored) {
        }
        try {
            Settings.System.putInt(ctx.getContentResolver(), "show_touches", touches ? 1 : 0);
            Settings.System.putInt(ctx.getContentResolver(), "pointer_location", pointer ? 1 : 0);
            Settings.System.putInt(ctx.getContentResolver(), "show_refresh_rate", rate ? 1 : 0);
            Settings.System.putInt(ctx.getContentResolver(), "min_refresh_rate", hz ? 120 : 0);
            Settings.System.putInt(ctx.getContentResolver(), "peak_refresh_rate", hz ? 120 : 0);
        } catch (Throwable ignored) {
        }
        if (wifi) {
            try {
                WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                if (wm != null) {
                    wm.getClass().getMethod("setVerboseLoggingEnabled", boolean.class).invoke(wm, Boolean.TRUE);
                }
            } catch (Throwable ignored) {
            }
        }
        prop("debug.egl.force_msaa", msaa ? "true" : "false");
        prop("debug.hwui.force_dark", dark ? "true" : "false");
        prop("debug.layout", layout ? "true" : "false");
        prop("debug.hwui.overdraw", over ? "show" : "false");
        prop("debug.hwui.show_layers_updates", layers ? "true" : "false");
        prop("debug.hwui.disable_overlays", overlays ? "true" : "false");
    }

    /** Root-запись. Её вызывает приёмник загрузки и тумблер в самом модуле. */
    public static void applyRoot(Context ctx) {
        if (ctx == null) {
            return;
        }
        boolean wifi = "1".equals(readApp(ctx, "dev_wifi"));
        boolean msaa = "1".equals(readApp(ctx, "dev_msaa"));
        boolean dark = "1".equals(readApp(ctx, "dev_dark"));
        boolean touches = "1".equals(readApp(ctx, "dev_touches"));
        boolean pointer = "1".equals(readApp(ctx, "dev_pointer"));
        boolean layout = "1".equals(readApp(ctx, "dev_layout"));
        boolean over = "1".equals(readApp(ctx, "dev_overdraw"));
        boolean layers = "1".equals(readApp(ctx, "dev_layers"));
        boolean scan = "1".equals(readApp(ctx, "dev_scan"));
        boolean overlays = "1".equals(readApp(ctx, "dev_overlays"));
        boolean hz = "1".equals(readApp(ctx, "dev_120"));
        boolean rate = "1".equals(readApp(ctx, "dev_hz"));
        String script = ""
                + "settings put global wifi_verbose_logging_enabled " + (wifi ? "1" : "0") + "\n"
                + "settings put global wifi_scan_throttle_enabled " + (scan ? "0" : "1") + "\n"
                + "settings put system show_touches " + (touches ? "1" : "0") + "\n"
                + "settings put system pointer_location " + (pointer ? "1" : "0") + "\n"
                + "settings put system show_refresh_rate " + (rate ? "1" : "0") + "\n"
                + "settings put system min_refresh_rate " + (hz ? "120" : "0") + "\n"
                + "settings put system peak_refresh_rate " + (hz ? "120" : "0") + "\n"
                + "setprop debug.egl.force_msaa " + (msaa ? "true" : "false") + "\n"
                + "setprop debug.hwui.force_dark " + (dark ? "true" : "false") + "\n"
                + "setprop debug.layout " + (layout ? "true" : "false") + "\n"
                + "setprop debug.hwui.overdraw " + (over ? "show" : "false") + "\n"
                + "setprop debug.hwui.show_layers_updates " + (layers ? "true" : "false") + "\n"
                + "setprop debug.hwui.disable_overlays " + (overlays ? "true" : "false") + "\n"
                + "exit\n";
        try {
            Process process = new ProcessBuilder("su").redirectErrorStream(true).start();
            OutputStream out = process.getOutputStream();
            out.write(script.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.flush();
            out.close();
            process.waitFor();
        } catch (Throwable ignored) {
        }
    }

    private static String readApp(Context ctx, String key) {
        try {
            String value = TargetStore.prefs(ctx).getString(key, "0");
            return value == null || value.length() == 0 ? "0" : value;
        } catch (Throwable t) {
            return flag(key, "0");
        }
    }

    private static void prop(String key, String value) {
        try {
            Class<?> clazz = Class.forName("android.os.SystemProperties");
            clazz.getMethod("set", String.class, String.class).invoke(null, key, value);
        } catch (Throwable ignored) {
        }
    }

    private static String flag(String key, String fallback) {
        String live = PrefsBus.peek(key);
        if (live != null && live.length() > 0) {
            return live;
        }
        try {
            long now = android.os.SystemClock.uptimeMillis();
            if (xprefs == null || now - xprefsAt > 800L) {
                xprefsAt = now;
                Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
                xprefs = clazz.getConstructor(String.class, String.class)
                        .newInstance("ru.nickstokes215.settings1plus", "targets");
                try {
                    clazz.getMethod("reload").invoke(xprefs);
                } catch (Throwable ignored) {
                }
            }
            Object value = xprefs.getClass().getMethod("getString", String.class, String.class)
                    .invoke(xprefs, key, null);
            if (value instanceof String && ((String) value).length() > 0) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }
}
