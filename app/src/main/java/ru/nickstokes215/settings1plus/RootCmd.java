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
        int display = intent.getIntExtra("display", -1);
        if ("front".equals(kind)) {
            final PendingResult pending = goAsync();
            final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            final int screen = display;
            new Thread(() -> {
                try {
                    String front = focusPkg(screen);
                    if (front.length() > 0 && !KillBack.blocked(app, front)) {
                        if (stopAndForget(front)) {
                            tell(app, front, screen);
                        }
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
        final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        if (KillBack.blocked(app, pkg)) {
            return;
        }
        final String target = pkg;
        final int screen = display;
        PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                if (stopAndForget(target)) {
                    tell(app, target, screen);
                }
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

    private static String focusPkg(int display) {
        String text = capture("dumpsys window displays 2>/dev/null | grep -E 'mDisplayId|Display #|mCurrentFocus|mFocusedApp' | head -n 80\n"
                + "dumpsys activity activities 2>/dev/null | grep -E 'Display #|mResumedActivity|topResumedActivity' | head -n 40\n"
                + "exit\n");
        int seen = -1;
        String fallback = "";
        String matched = "";
        String[] lines = text.split("\n");
        java.util.regex.Pattern displayPattern = java.util.regex.Pattern.compile("(?:mDisplayId=|Display #)(\\d+)");
        java.util.regex.Pattern pkgPattern = java.util.regex.Pattern.compile("([a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z0-9_]+)+)/");
        for (int i = 0; i < lines.length; i++) {
            java.util.regex.Matcher displayMatch = displayPattern.matcher(lines[i]);
            if (displayMatch.find()) {
                try {
                    seen = Integer.parseInt(displayMatch.group(1));
                } catch (Throwable ignored) {
                }
            }
            java.util.regex.Matcher pkgMatch = pkgPattern.matcher(lines[i]);
            if (!pkgMatch.find()) {
                continue;
            }
            String found = pkgMatch.group(1);
            if (found == null || shellPkg(found)) {
                continue;
            }
            if (fallback.length() == 0) {
                fallback = found;
            }
            if (display < 0 || seen == display) {
                matched = found;
                if (display >= 0 && seen == display) {
                    break;
                }
            }
        }
        return matched.length() > 0 ? matched : fallback;
    }

    private static boolean shellPkg(String pkg) {
        String low = pkg.toLowerCase(java.util.Locale.ROOT);
        return "ru.nickstokes215.settings1plus".equals(pkg) || low.contains("systemui")
                || low.contains("launcher") || "android".equals(pkg) || low.contains("inputmethod");
    }

    /** force-stop на Oxygen оставляет карточку. Номер задачи снимаем отдельно. */
    private static boolean stopAndForget(String pkg) {
        String recents = capture("dumpsys activity recents 2>/dev/null | head -n 240\nexit\n");
        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<String>();
        String[] lines = recents.split("\n");
        String lastId = "";
        java.util.regex.Pattern idPattern = java.util.regex.Pattern.compile("#(\\d+)");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            java.util.regex.Matcher idMatch = idPattern.matcher(line);
            java.util.regex.Matcher taskMatch = java.util.regex.Pattern.compile("taskId=(\\d+)").matcher(line);
            if (taskMatch.find()) {
                lastId = taskMatch.group(1);
            } else if (idMatch.find() && (line.contains("Task") || line.contains("Recent"))) {
                lastId = idMatch.group(1);
            }
            if (lastId.length() > 0 && line.contains(pkg)) {
                ids.add(lastId);
            }
        }
        StringBuilder script = new StringBuilder();
        script.append("for id in $(dumpsys activity recents 2>/dev/null | grep -F '")
                .append(pkg)
                .append("' | grep -oE '#[0-9]+|taskId=[0-9]+' | grep -oE '[0-9]+' | sort -u); do\n");
        script.append("am task remove \"$id\"\n");
        script.append("cmd activity remove-task \"$id\"\n");
        script.append("done\n");
        java.util.Iterator<String> it = ids.iterator();
        while (it.hasNext()) {
            String id = it.next();
            script.append("am task remove ").append(id).append("\n");
            script.append("cmd activity remove-task ").append(id).append("\n");
        }
        script.append("am force-stop ").append(pkg).append("\n");
        it = ids.iterator();
        while (it.hasNext()) {
            String id = it.next();
            script.append("am task remove ").append(id).append("\n");
            script.append("cmd activity remove-task ").append(id).append("\n");
        }
        script.append("exit\n");
        return run(script.toString());
    }

    private static void tell(Context ctx, String pkg, int display) {
        String label = pkg;
        try {
            android.content.pm.PackageManager pm = ctx.getPackageManager();
            android.content.pm.ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            CharSequence name = pm.getApplicationLabel(info);
            if (name != null && name.toString().trim().length() > 0) {
                label = name.toString();
            }
        } catch (Throwable ignored) {
        }
        final String text = "Приложение " + label + " закрыто.";
        final Context app = ctx;
        final int screen = display;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                try {
                    Context shown = app;
                    if (screen >= 0) {
                        android.hardware.display.DisplayManager manager = (android.hardware.display.DisplayManager)
                                app.getSystemService(Context.DISPLAY_SERVICE);
                        android.view.Display panel = manager == null ? null : manager.getDisplay(screen);
                        if (panel != null) {
                            shown = app.createDisplayContext(panel);
                        }
                    }
                    android.widget.Toast.makeText(shown, text, android.widget.Toast.LENGTH_SHORT).show();
                } catch (Throwable ignored) {
                }
                try {
                    android.app.NotificationManager nm = (android.app.NotificationManager)
                            app.getSystemService(Context.NOTIFICATION_SERVICE);
                    if (nm != null) {
                    String channel = "s1p-kill2";
                    if (android.os.Build.VERSION.SDK_INT >= 26) {
                        android.app.NotificationChannel pipe = new android.app.NotificationChannel(
                                channel, "Закрытие", android.app.NotificationManager.IMPORTANCE_HIGH);
                        pipe.setSound(null, null);
                        nm.createNotificationChannel(pipe);
                    }
                    android.app.Notification note = new android.app.Notification.Builder(app, channel)
                            .setSmallIcon(android.R.drawable.ic_menu_close_clear_cancel)
                            .setContentTitle(text)
                            .setTicker(text)
                            .setTimeoutAfter(4000L)
                            .setAutoCancel(true)
                            .build();
                    nm.notify(0x51a710, note);
                    }
                } catch (Throwable ignored) {
                }
                try {
                    KillBack.say(app, text);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static String focusPkgOld() {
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
