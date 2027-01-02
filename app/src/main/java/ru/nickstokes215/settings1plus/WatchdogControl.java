package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

/**
 * Настройки «Сетевого сторожа» и переключение режимов.
 * Активен строго один режим: LSPosed внутри процесса или Root снаружи.
 */
public final class WatchdogControl {

    public static final String KEY_ENABLED = "watchdog_enabled";
    public static final String KEY_MODE = "watchdog_mode";
    public static final String KEY_PKG = "watchdog_target_pkg";
    public static final String KEY_URL = "watchdog_check_url";
    public static final String KEY_NOTE = "watchdog_show_notification";
    public static final String KEY_AUTO = "watchdog_auto_restart";
    public static final String KEY_THRESHOLD = "watchdog_fail_threshold";
    public static final String KEY_INTERVAL = "watchdog_interval_sec";
    public static final String KEY_SCREEN = "watchdog_screen_on_only";

    public static final String KEY_STATUS = "watchdog_status";
    public static final String KEY_TCP = "watchdog_tcp";
    public static final String KEY_QUIC = "watchdog_quic";
    public static final String KEY_JAVA = "watchdog_java_sockets";
    public static final String KEY_LAST = "watchdog_last_ms";
    public static final String KEY_ACTION = "watchdog_last_action";
    public static final String KEY_BEAT = "watchdog_hook_beat";
    public static final String KEY_FAILS = "watchdog_fail_run";
    public static final String KEY_RESTART_AT = "watchdog_restart_at";

    public static final String MODE_LSPOSED = "LSPOSED";
    public static final String MODE_ROOT = "ROOT";

    public static final String ST_ONLINE = "ONLINE";
    public static final String ST_IDLE = "IDLE";
    public static final String ST_STOPPED = "STOPPED";
    public static final String ST_NET = "NET_DOWN";
    public static final String ST_BROKEN = "BROKEN";

    public static final String ACTION_CFG = "ru.nickstokes215.settings1plus.WATCHDOG_CFG";
    public static final String ACTION_CHECK = "ru.nickstokes215.settings1plus.WATCHDOG_CHECK";
    public static final String ACTION_BEAT = "ru.nickstokes215.settings1plus.WATCHDOG_BEAT";
    public static final String ACTION_RESTART = "ru.nickstokes215.settings1plus.WATCHDOG_RESTART";
    public static final String ACTION_START = "ru.nickstokes215.settings1plus.WATCHDOG_START";
    public static final String ACTION_STOP = "ru.nickstokes215.settings1plus.WATCHDOG_STOP";

    public static final String MODULE = "ru.nickstokes215.settings1plus";
    public static final long RESTART_COOLDOWN_MS = 120000L;

    private WatchdogControl() {
    }

    public static boolean enabled(Context ctx) {
        return "1".equals(TargetStore.get(ctx, KEY_ENABLED, "0"));
    }

    public static String mode(Context ctx) {
        String mode = TargetStore.get(ctx, KEY_MODE, MODE_LSPOSED);
        return MODE_ROOT.equals(mode) ? MODE_ROOT : MODE_LSPOSED;
    }

    public static String pkg(Context ctx) {
        return safePkg(TargetStore.get(ctx, KEY_PKG, "ai.x.grok"));
    }

    public static String url(Context ctx) {
        return safeUrl(TargetStore.get(ctx, KEY_URL, "https://grok.com"));
    }

    public static boolean showNote(Context ctx) {
        return !"0".equals(TargetStore.get(ctx, KEY_NOTE, "1"));
    }

    public static boolean autoRestart(Context ctx) {
        return "1".equals(TargetStore.get(ctx, KEY_AUTO, "0"));
    }

    public static int threshold(Context ctx) {
        return clamp(TargetStore.get(ctx, KEY_THRESHOLD, "2"), 1, 10, 2);
    }

    public static int intervalSec(Context ctx) {
        return clamp(TargetStore.get(ctx, KEY_INTERVAL, "30"), 10, 300, 30);
    }

    public static boolean screenOnly(Context ctx) {
        return !"0".equals(TargetStore.get(ctx, KEY_SCREEN, "1"));
    }

    /** Пакет только из букв, цифр и точек. Чужая строка не попадёт в shell. */
    public static String safePkg(String raw) {
        if (raw == null) {
            return "ai.x.grok";
        }
        String pkg = raw.trim();
        if (!pkg.matches("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+")) {
            return "ai.x.grok";
        }
        return pkg;
    }

    public static String safeUrl(String raw) {
        if (raw == null) {
            return "https://grok.com";
        }
        String url = raw.trim();
        if (url.length() < 8 || url.length() > 180 || url.indexOf(' ') >= 0 || url.indexOf('\n') >= 0) {
            return "https://grok.com";
        }
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            return "https://grok.com";
        }
        return url;
    }

    /**
     * Включён LSPosed — root-сервис гасится.
     * Включён Root — сервис поднимается, хук сам увидит чужой режим и замолчит.
     * Тумблер выключен — ни сервис, ни уведомление.
     */
    public static void apply(Context ctx) {
        if (ctx == null) {
            return;
        }
        Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        TargetStore.expose(app);
        boolean on = enabled(app);
        String mode = mode(app);
        pushConfig(app);
        if (!on || !MODE_ROOT.equals(mode)) {
            try {
                app.stopService(new Intent(app, WatchdogRootService.class));
            } catch (Throwable ignored) {
            }
            if (!on) {
                WatchdogNotes.cancel(app);
            }
            return;
        }
        Intent svc = new Intent(app, WatchdogRootService.class);
        svc.setAction(ACTION_START);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                app.startForegroundService(svc);
            } else {
                app.startService(svc);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Настройки уходят в целевой пакет, чтобы хук подхватил режим без перезапуска. */
    public static void pushConfig(Context ctx) {
        try {
            Intent cfg = new Intent(ACTION_CFG);
            cfg.setPackage(pkg(ctx));
            cfg.putExtra("enabled", enabled(ctx) ? "1" : "0");
            cfg.putExtra("mode", mode(ctx));
            ctx.sendBroadcast(cfg);
        } catch (Throwable ignored) {
        }
    }

    public static void checkNow(Context ctx) {
        if (ctx == null) {
            return;
        }
        Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        if (!enabled(app)) {
            return;
        }
        if (MODE_ROOT.equals(mode(app))) {
            Intent svc = new Intent(app, WatchdogRootService.class);
            svc.setAction(ACTION_CHECK);
            try {
                if (Build.VERSION.SDK_INT >= 26) {
                    app.startForegroundService(svc);
                } else {
                    app.startService(svc);
                }
            } catch (Throwable ignored) {
            }
            return;
        }
        try {
            Intent check = new Intent(ACTION_CHECK);
            check.setPackage(pkg(app));
            check.putExtra("enabled", enabled(app) ? "1" : "0");
            check.putExtra("mode", mode(app));
            app.sendBroadcast(check);
        } catch (Throwable ignored) {
        }
    }

    /** force-stop и сразу главная Activity. Пакет уже очищен от лишних символов. */
    public static void restartApp(Context ctx) {
        if (ctx == null) {
            return;
        }
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        final String target = pkg(app);
        new Thread(() -> {
            RootCmd.run("am force-stop " + target + "\nexit\n");
            try {
                Thread.sleep(400L);
            } catch (InterruptedException ignored) {
            }
            RootCmd.run("am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p "
                    + target + "\nexit\n");
            try {
                Intent launch = app.getPackageManager().getLaunchIntentForPackage(target);
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    app.startActivity(launch);
                }
            } catch (Throwable ignored) {
            }
            writeStatus(app, ST_STOPPED, "0", "0", "0", "Перезапуск " + target, 0L);
        }, "watchdog-restart").start();
    }

    public static void writeStatus(Context ctx, String status, String tcp, String quic, String javaSockets,
                                    String action, long beat) {
        if (ctx == null) {
            return;
        }
        try {
            SharedPreferences.Editor ed = TargetStore.prefs(ctx).edit();
            ed.putString(KEY_STATUS, status == null ? "" : status);
            ed.putString(KEY_TCP, tcp == null ? "" : tcp);
            ed.putString(KEY_QUIC, quic == null ? "" : quic);
            ed.putString(KEY_JAVA, javaSockets == null ? "" : javaSockets);
            ed.putString(KEY_LAST, Long.toString(System.currentTimeMillis()));
            if (action != null) {
                ed.putString(KEY_ACTION, action);
            }
            if (beat > 0L) {
                ed.putString(KEY_BEAT, Long.toString(beat));
            }
            ed.commit();
            TargetStore.expose(ctx);
        } catch (Throwable ignored) {
        }
    }

    public static long lastBeat(Context ctx) {
        return parseLong(TargetStore.get(ctx, KEY_BEAT, "0"));
    }

    public static long lastRestart(Context ctx) {
        return parseLong(TargetStore.get(ctx, KEY_RESTART_AT, "0"));
    }

    public static void markRestart(Context ctx) {
        try {
            TargetStore.prefs(ctx).edit()
                    .putString(KEY_RESTART_AT, Long.toString(System.currentTimeMillis()))
                    .putString(KEY_FAILS, "0")
                    .commit();
            TargetStore.expose(ctx);
        } catch (Throwable ignored) {
        }
    }

    public static int fails(Context ctx) {
        return clamp(TargetStore.get(ctx, KEY_FAILS, "0"), 0, 99, 0);
    }

    public static void setFails(Context ctx, int n) {
        try {
            TargetStore.prefs(ctx).edit().putString(KEY_FAILS, Integer.toString(Math.max(0, n))).commit();
        } catch (Throwable ignored) {
        }
    }

    private static int clamp(String raw, int min, int max, int fallback) {
        try {
            int n = Integer.parseInt(raw == null ? "" : raw.trim());
            if (n < min || n > max) {
                return fallback;
            }
            return n;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static long parseLong(String raw) {
        try {
            return Long.parseLong(raw == null ? "0" : raw.trim());
        } catch (Throwable ignored) {
            return 0L;
        }
    }
}
