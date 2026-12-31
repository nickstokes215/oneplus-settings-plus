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
        apply(ctx, true);
    }

    /** Тумблер в модуле. Включил — команда сразу. Выключил — обратная команда сразу, не ждёт перезагрузки. */
    public static boolean applyRoot(Context ctx) {
        Tr.attach(ctx);
        return apply(ctx, false);
    }

    private static boolean apply(Context ctx, boolean boot) {
        Tr.attach(ctx);
        if (ctx == null) {
            return false;
        }
        boolean wifi = "1".equals(readApp(ctx, "dev_wifi"));
        boolean msaa = "1".equals(readApp(ctx, "dev_msaa"));
        boolean dark = "1".equals(readApp(ctx, "dev_dark"));
        boolean rate = "1".equals(readApp(ctx, "dev_hz"));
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
        script.append("exit\n");
        try {
            Process process = new ProcessBuilder("su").redirectErrorStream(true).start();
            OutputStream out = process.getOutputStream();
            out.write(script.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.flush();
            out.close();
            java.io.InputStream in = process.getInputStream();
            byte[] sink = new byte[256];
            while (in.read(sink) >= 0) {
                // Буфер su нельзя оставлять полным: иначе процесс встанет, а модуль будет выглядеть упавшим.
            }
            boolean done = process.waitFor(12, java.util.concurrent.TimeUnit.SECONDS);
            if (!done) {
                process.destroy();
                return false;
            }
            note(Tr.t("команды разработчика ") + (boot ? Tr.t("после загрузки") : Tr.t("с тумблера")));
            return process.exitValue() == 0;
        } catch (Throwable t) {
            note("команды разработчика не ушли " + t.getClass().getSimpleName());
            return false;
        }
    }

    /** В обычном процессе модуля Xposed нет. Лог не должен ронять экран. */
    private static void note(String text) {
        try {
            XposedBridge.log("SettingsPlus: " + text);
        } catch (Throwable ignored) {
        }
    }

    private static String readApp(Context ctx, String key) {
        Tr.attach(ctx);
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
