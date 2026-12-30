package ru.nickstokes215.settings1plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Команды root из процесса модуля. Интерфейс часто не имеет права гасить чужие пакеты сам.
 */
public final class RootCmd extends BroadcastReceiver {

    public static final String ACTION = "ru.nickstokes215.settings1plus.ROOT_CMD";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION.equals(intent.getAction())) {
            return;
        }
        String kind = intent.getStringExtra("kind");
        String pkg = clean(intent.getStringExtra("pkg"));
        if (!"stop".equals(kind) || pkg.length() == 0) {
            return;
        }
        final String body = "am force-stop " + pkg + "\nexit\n";
        PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                run(body);
            } finally {
                pending.finish();
            }
        }, "s1p-root").start();
    }

    static boolean run(String script) {
        String[] bins = {
                "su",
                "/system/bin/su",
                "/debug_ramdisk/su",
                "/data/adb/ksu/bin/su",
                "/data/adb/magisk/su"
        };
        for (int i = 0; i < bins.length; i++) {
            try {
                Process process = new ProcessBuilder(bins[i]).redirectErrorStream(true).start();
                process.getOutputStream().write(script.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                process.getOutputStream().flush();
                process.getOutputStream().close();
                if (process.waitFor(12, java.util.concurrent.TimeUnit.SECONDS) && process.exitValue() == 0) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    static String clean(String raw) {
        if (raw == null) {
            return "";
        }
        String pkg = raw.trim();
        if (!pkg.matches("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+")) {
            return "";
        }
        return pkg;
    }
}
