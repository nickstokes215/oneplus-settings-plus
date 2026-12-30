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
        if ("front".equals(kind)) {
            final PendingResult pending = goAsync();
            final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            new Thread(() -> {
                try {
                    String front = focusPkg();
                    if (front.length() > 0 && !KillBack.blocked(app, front)) {
                        run("am force-stop " + front + "\nexit\n");
                    }
                } finally {
                    pending.finish();
                }
            }, "s1p-front").start();
            return;
        }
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

    private static String focusPkg() {
        String text = capture("dumpsys window 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp' | head -n 8\n"
                + "dumpsys activity activities 2>/dev/null | grep -E 'mResumedActivity|topResumedActivity' | head -n 8\n"
                + "exit\n");
        String[] skip = {"systemui", "launcher", "android", "inputmethod"};
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("([a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z0-9_]+)+)/")
                .matcher(text);
        while (matcher.find()) {
            String pkg = matcher.group(1);
            if (pkg == null || "ru.nickstokes215.settings1plus".equals(pkg)) {
                continue;
            }
            String low = pkg.toLowerCase(java.util.Locale.ROOT);
            boolean shell = false;
            for (int i = 0; i < skip.length; i++) {
                if (low.contains(skip[i])) {
                    shell = true;
                    break;
                }
            }
            if (!shell) {
                return pkg;
            }
        }
        return "";
    }

    private static String capture(String script) {
        String[] bins = {
                "su",
                "/system/bin/su",
                "/debug_ramdisk/su",
                "/data/adb/ksu/bin/su",
                "/data/adb/magisk/su"
        };
        byte[] body = script.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        for (int i = 0; i < bins.length; i++) {
            try {
                Process process = new ProcessBuilder(bins[i]).redirectErrorStream(true).start();
                process.getOutputStream().write(body);
                process.getOutputStream().flush();
                process.getOutputStream().close();
                java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
                byte[] chunk = new byte[512];
                java.io.InputStream in = process.getInputStream();
                long until = android.os.SystemClock.uptimeMillis() + 4000L;
                while (android.os.SystemClock.uptimeMillis() < until) {
                    int n = in.read(chunk);
                    if (n < 0) {
                        break;
                    }
                    if (n == 0) {
                        continue;
                    }
                    buf.write(chunk, 0, n);
                    if (buf.size() > 16000) {
                        break;
                    }
                }
                process.destroy();
                String text = buf.toString(java.nio.charset.StandardCharsets.UTF_8.name());
                if (text.contains("/") || text.contains("Focus")) {
                    return text;
                }
            } catch (Throwable ignored) {
            }
        }
        return "";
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
