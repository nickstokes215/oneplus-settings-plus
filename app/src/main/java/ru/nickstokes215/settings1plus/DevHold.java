package ru.nickstokes215.settings1plus;

import android.content.Context;

import java.io.OutputStream;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Пункты «Для разработчиков», которые Oxygen гасит на перезагрузке.
 * Касания, указатель, границы, перерисовка, слои, наложения и поиск Wi-Fi
 * переживают перезагрузку сами, поэтому модуль их больше не переписывает.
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
                    // Несколько секунд: Wi-Fi и SurfaceFlinger поднимаются не в ту же миллисекунду, что процесс.
                    new android.os.Handler(ctx.getMainLooper()).postDelayed(() -> applyBoot(ctx), 8000L);
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: разработчик " + t);
        }
    }

    /**
     * После загрузки и после рестарта Интерфейса. Включённый тумблер — команда.
     * Выключенный здесь ничего не пишет: системный пункт, который пользователь включил сам, не гасим.
     */
    public static void applyBoot(Context ctx) {
        Tr.attach(ctx);
        apply(ctx, true, null);
    }

    /** Тумблер в модуле. Включил — команда сразу. Выключил — обратная команда сразу, не ждёт перезагрузки. */
    public static boolean applyRoot(Context ctx, String key) {
        Tr.attach(ctx);
        return apply(ctx, false, key);
    }

    /**
     * Адрес точки из текущей сети. Пустой или нулевой BSSID заменяется запасным,
     * чтобы служба adb получила непустую строку.
     */
    private static final String BSSID =
            "B=$(cmd wifi status 2>/dev/null | sed -n \"s/.*BSSID: \\([0-9a-fA-F:][0-9a-fA-F:]*\\).*/\\1/p\" | grep -v \"02:00:00:00:00:00\" | head -n1 | tr A-F a-f); [ -z \"$B\" ] && B=50:c7:bf:37:4d:b1\n";

    /** Без отдельного порта: служба adb, прежнее состояние USB-отладки возвращается. */
    private static final String WIFI_PAIR =
            BSSID
                    + "settings put global development_settings_enabled 1\n"
                    + "U=$(settings get global adb_enabled); [ \"$U\" != \"1\" ] && settings put global adb_enabled 1 && sleep 1\n"
                    + "service call adb 4 i32 1 s16 \"$B\"; sleep 1\n"
                    + "settings put global adb_wifi_enabled 1; sleep 1\n"
                    + "[ \"$U\" != \"1\" ] && settings put global adb_enabled 0\n";

    /** Порт 5555: adbd слушает его, USB-отладка остаётся включённой. */
    private static final String WIFI_PORT =
            BSSID
                    + "settings put global development_settings_enabled 1\n"
                    + "settings put global adb_enabled 1\n"
                    + "setprop service.adb.tcp.port 5555\n"
                    + "stop adbd; sleep 1; start adbd; sleep 1\n"
                    + "service call adb 4 i32 1 s16 \"$B\"; sleep 1\n"
                    + "settings put global adb_wifi_enabled 1\n";

    private static boolean apply(Context ctx, boolean boot, String key) {
        Tr.attach(ctx);
        if (ctx == null) {
            return false;
        }
        synchronized (DevHold.class) {
            boolean touchProps = boot
                    || "dev_wifi".equals(key) || "dev_msaa".equals(key)
                    || "dev_dark".equals(key) || "dev_hz".equals(key);
            boolean propsOk = !touchProps || applyProps(ctx, boot);
            boolean adbOk = applyAdb(ctx, boot, key);
            return propsOk && adbOk;
        }
    }

    private static boolean applyProps(Context ctx, boolean boot) {
        boolean wifi = "1".equals(readApp(ctx, "dev_wifi", "0"));
        boolean msaa = "1".equals(readApp(ctx, "dev_msaa", "0"));
        boolean dark = "1".equals(readApp(ctx, "dev_dark", "0"));
        boolean rate = "1".equals(readApp(ctx, "dev_hz", "0"));
        StringBuilder script = new StringBuilder();
        if (wifi) {
            script.append("cmd wifi set-verbose-logging enabled\n");
        } else if (!boot) {
            script.append("cmd wifi set-verbose-logging disabled\n");
        }
        if (msaa) {
            script.append("setprop debug.egl.force_msaa true\n");
        } else if (!boot) {
            script.append("setprop debug.egl.force_msaa false\n");
        }
        if (dark) {
            script.append("setprop debug.hwui.force_dark true\n");
        } else if (!boot) {
            script.append("setprop debug.hwui.force_dark false\n");
        }
        if (rate) {
            script.append("service call SurfaceFlinger 1034 i32 1\n");
        } else if (!boot) {
            script.append("service call SurfaceFlinger 1034 i32 0\n");
        }
        if (script.length() == 0) {
            return true;
        }
        script.append("exit 0\n");
        boolean ok = rootCapture(script.toString(), 12, false) != null;
        if (ok) {
            note(Tr.t("команды разработчика ") + (boot ? Tr.t("после загрузки") : Tr.t("с тумблера")));
        }
        return ok;
    }

    /**
     * USB по умолчанию включён и после загрузки пишется снова. Wi-Fi по умолчанию выключен:
     * при загрузке выключенный пункт ничего не пишет. Выключение тумблера шлёт обратную команду сразу.
     * Чужой тумблер карточки adbd заново не перезапускает.
     */
    private static boolean applyAdb(Context ctx, boolean boot, String key) {
        boolean usbOn = "1".equals(readApp(ctx, "dev_adb", "1"));
        boolean wifiOn = "1".equals(readApp(ctx, "dev_adb_wifi", "0"));
        String mode = readApp(ctx, "dev_adb_wifi_mode", "pair");
        boolean usbKey = "dev_adb".equals(key);
        boolean wifiKey = "dev_adb_wifi".equals(key) || "dev_adb_wifi_mode".equals(key);
        boolean writeUsb = boot ? usbOn : usbKey;
        boolean writeWifi = boot ? wifiOn : (wifiKey && (wifiOn || "dev_adb_wifi".equals(key)));
        if (usbKey && wifiOn) {
            writeWifi = true;
        }
        if (!writeUsb && !writeWifi) {
            return true;
        }
        StringBuilder script = new StringBuilder();
        if (writeUsb) {
            if (usbOn) {
                script.append("settings put global development_settings_enabled 1\n");
                script.append("settings put global adb_enabled 1\n");
            } else {
                script.append("settings put global adb_enabled 0\n");
            }
        }
        if (writeWifi) {
            if (wifiOn) {
                script.append("5555".equals(mode) ? WIFI_PORT : WIFI_PAIR);
            } else {
                script.append(wifiOff(usbOn));
            }
        }
        script.append("exit 0\n");
        boolean ok = rootCapture(script.toString(), 20, true) != null;
        if (ok) {
            note(Tr.t("отладка ") + (boot ? Tr.t("после загрузки") : Tr.t("с тумблера")));
        } else {
            note("отладка не ушла");
        }
        return ok;
    }

    private static String wifiOff(boolean usbOn) {
        return "settings put global adb_wifi_enabled 0\n"
                + "setprop service.adb.tcp.port -1\n"
                + "stop adbd; sleep 1; start adbd; sleep 1\n"
                + "settings put global adb_enabled " + (usbOn ? "1" : "0") + "\n";
    }

    public static String usbOnScript() {
        return "settings put global development_settings_enabled 1\n"
                + "settings put global adb_enabled 1\n";
    }

    public static String usbOffScript() {
        return "settings put global adb_enabled 0\n";
    }

    public static String wifiPairScript() {
        return WIFI_PAIR;
    }

    public static String wifiPortScript() {
        return WIFI_PORT;
    }

    public static String wifiLogOnScript() {
        return "cmd wifi set-verbose-logging enabled\n";
    }

    public static String wifiLogOffScript() {
        return "cmd wifi set-verbose-logging disabled\n";
    }

    public static String msaaOnScript() {
        return "setprop debug.egl.force_msaa true\n";
    }

    public static String msaaOffScript() {
        return "setprop debug.egl.force_msaa false\n";
    }

    public static String darkOnScript() {
        return "setprop debug.hwui.force_dark true\n";
    }

    public static String darkOffScript() {
        return "setprop debug.hwui.force_dark false\n";
    }

    public static String hzOnScript() {
        return "service call SurfaceFlinger 1034 i32 1\n";
    }

    public static String hzOffScript() {
        return "service call SurfaceFlinger 1034 i32 0\n";
    }

    /** Что сейчас в свойстве порта и слушает ли кто-нибудь 5555. */
    public static String adbPort() {
        String out = rootCapture(
                "getprop service.adb.tcp.port; (ss -tlnp 2>/dev/null || netstat -tlnp 2>/dev/null) | grep 5555; exit 0\n",
                12, true);
        if (out == null) {
            return Tr.t("Проверка порта не ответила.");
        }
        String trimmed = out.trim();
        boolean listen = false;
        boolean prop = false;
        String[] lines = trimmed.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if ("5555".equals(line)) {
                prop = true;
            }
            String low = line.toLowerCase(java.util.Locale.ROOT);
            if (line.contains("5555") && (low.contains("listen") || low.contains("adbd"))) {
                listen = true;
            }
        }
        String head;
        if (listen) {
            head = Tr.t("Успех: порт 5555 слушает.");
        } else if (prop) {
            head = Tr.t("Неудача: свойство порта 5555, но слушателя в списке нет.");
        } else if (trimmed.length() == 0) {
            head = Tr.t("Неудача: порт 5555 не слушает.");
        } else {
            head = Tr.t("Неудача: порт 5555 не слушает.");
        }
        if (trimmed.length() == 0) {
            return head;
        }
        return head + "\n" + trimmed;
    }

    /**
     * Чистый процесс: без LD_PRELOAD и со своим PATH, как в команде отладки.
     * null — команда не дождалась ответа. Пустой вывод при успехе — пустая строка, не ошибка.
     */
    private static String rootCapture(String script, int seconds, boolean clean) {
        Process process = null;
        try {
            ProcessBuilder pb = clean
                    ? new ProcessBuilder(
                    "/system/bin/env", "-u", "LD_PRELOAD", "-u", "LD_LIBRARY_PATH",
                    "PATH=/system/bin:/system/xbin:/sbin:/debug_ramdisk", "su")
                    : new ProcessBuilder("su");
            pb.redirectErrorStream(true);
            try {
                process = pb.start();
            } catch (Throwable first) {
                if (!clean) {
                    throw first;
                }
                process = new ProcessBuilder("su").redirectErrorStream(true).start();
            }
            OutputStream out = process.getOutputStream();
            out.write(script.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.flush();
            out.close();
            java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            java.io.InputStream in = process.getInputStream();
            byte[] sink = new byte[512];
            long deadline = android.os.SystemClock.uptimeMillis() + seconds * 1000L;
            while (android.os.SystemClock.uptimeMillis() < deadline) {
                if (in.available() > 0) {
                    int n = in.read(sink);
                    if (n < 0) {
                        break;
                    }
                    if (n > 0) {
                        buf.write(sink, 0, n);
                    }
                    continue;
                }
                try {
                    process.exitValue();
                    int n;
                    while ((n = in.read(sink)) >= 0) {
                        if (n > 0) {
                            buf.write(sink, 0, n);
                        }
                    }
                    break;
                } catch (IllegalThreadStateException running) {
                    try {
                        Thread.sleep(40L);
                    } catch (InterruptedException ignored) {
                        break;
                    }
                }
            }
            if (process.isAlive()) {
                process.destroy();
                return null;
            }
            if (process.exitValue() != 0) {
                return null;
            }
            return new String(buf.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Throwable t) {
            note("команды разработчика не ушли " + t.getClass().getSimpleName());
            if (process != null) {
                process.destroy();
            }
            return null;
        }
    }

    /** В обычном процессе модуля Xposed нет. Лог не должен ронять экран. */
    private static void note(String text) {
        try {
            XposedBridge.log("SettingsPlus: " + text);
        } catch (Throwable ignored) {
        }
    }

    /**
     * В процессе Настроек своего файла нет: там читается файл модуля.
     * В самом модуле — сразу свежая запись, без ожидания чужого просмотра.
     * У отладки по USB запасное значение «1», у остальных пунктов «0», у способа — «pair».
     */
    private static String readApp(Context ctx, String key, String fallback) {
        boolean own = false;
        try {
            own = ctx != null && "ru.nickstokes215.settings1plus".equals(ctx.getPackageName());
        } catch (Throwable ignored) {
        }
        if (own) {
            try {
                return TargetStore.get(ctx, key, fallback);
            } catch (Throwable t) {
                return flag(key, fallback);
            }
        }
        return flag(key, fallback);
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
