package ru.nickstokes215.settings1plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import de.robv.android.xposed.XposedBridge;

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
        if ("card".equals(kind)) {
            if (pkg.length() == 0) {
                return;
            }
            final String target = pkg;
            final PendingResult pending = goAsync();
            new Thread(() -> {
                try {
                    dropCard(target);
                } finally {
                    pending.finish();
                }
            }, "s1p-card").start();
            return;
        }
        if ("front".equals(kind)) {
            final PendingResult pending = goAsync();
            final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            final int screen = display;
            new Thread(() -> {
                try {
                    String front = focusPkg(screen);
                    if (front.length() > 0 && !KillBack.blocked(app, front)) {
                if (stopAndForget(app, front)) {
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
                if (stopAndForget(app, target)) {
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

    /** Карточка недавних. Номер задачи ищется рядом с именем пакета, затем три команды снятия. */
    private static void dropCard(String pkg) {
        String dump = read("dumpsys activity recents 2>/dev/null | head -n 700\nexit\n", 180000, 7000);
        java.util.LinkedHashSet<String> ids = taskIds(dump, pkg);
        String sample = "";
        if (ids.isEmpty() && dump.length() > 0) {
            int at = dump.indexOf(pkg);
            if (at >= 0) {
                int from = Math.max(0, at - 80);
                int to = Math.min(dump.length(), at + pkg.length() + 40);
                sample = dump.substring(from, to).replace('\n', ' ');
            }
        }
        XposedBridge.log("SettingsPlus: карточка root id=" + ids + " байт=" + dump.length()
                + (sample.length() == 0 ? "" : " кусок=" + sample));
        if (ids.isEmpty()) {
            return;
        }
        StringBuilder script = new StringBuilder("set +e\n");
        java.util.Iterator<String> it = ids.iterator();
        while (it.hasNext()) {
            String id = it.next();
            script.append("am task remove ").append(id).append('\n');
            script.append("cmd activity remove-task ").append(id).append('\n');
            script.append("cmd activity task remove ").append(id).append('\n');
        }
        script.append("echo CARD_DONE\nexit\n");
        String out = read(script.toString(), 8000, 8000);
        String flat = out.replace('\n', ' ').trim();
        if (flat.length() > 180) {
            flat = flat.substring(0, 180);
        }
        XposedBridge.log("SettingsPlus: карточка root ответ " + flat);
    }

    private static boolean stopAndForget(Context ctx, String pkg) {
        String safe = clean(pkg);
        java.util.LinkedHashSet<String> ids = taskIds(read(
                "dumpsys activity recents 2>/dev/null | head -n 400\nexit\n", 120000, 5000), safe);
        StringBuilder script = new StringBuilder();
        java.util.Iterator<String> it = ids.iterator();
        while (it.hasNext()) {
            String id = it.next();
            script.append("am task remove ").append(id).append('\n');
            script.append("cmd activity remove-task ").append(id).append('\n');
        }
        script.append("am force-stop ").append(safe).append('\n');
        script.append("sleep 0.4\n");
        script.append("exit\n");
        boolean ok = run(script.toString());
        java.util.LinkedHashSet<String> again = taskIds(read(
                "dumpsys activity recents 2>/dev/null | head -n 400\nexit\n", 120000, 5000), safe);
        if (!ids.equals(again)) {
            note(ctx, "недавние " + safe + " было " + ids + " стало " + again);
        }
        if (!again.isEmpty()) {
            StringBuilder second = new StringBuilder();
            it = again.iterator();
            while (it.hasNext()) {
                String id = it.next();
                second.append("am task remove ").append(id).append('\n');
                second.append("cmd activity remove-task ").append(id).append('\n');
            }
            second.append("exit\n");
            run(second.toString());
        }
        return ok;
    }

    private static java.util.LinkedHashSet<String> taskIds(String dump, String pkg) {
        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<String>();
        if (dump == null || pkg == null || pkg.length() == 0) {
            return ids;
        }
        String[] lines = dump.split("\n");
        String last = "";
        java.util.regex.Pattern hash = java.util.regex.Pattern.compile("Task\\{[^#\\n]*#(\\d+)");
        java.util.regex.Pattern tid = java.util.regex.Pattern.compile("taskId=(\\d+)");
        boolean seen = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            java.util.regex.Matcher hashMatch = hash.matcher(line);
            if (hashMatch.find()) {
                last = hashMatch.group(1);
            }
            java.util.regex.Matcher idMatch = tid.matcher(line);
            if (idMatch.find()) {
                last = idMatch.group(1);
            }
            if (line.contains(pkg) && last.length() > 0) {
                ids.add(last);
                if (!seen) {
                    seen = true;
                }
            }
        }
        return ids;
    }

    private static void note(Context ctx, String line) {
        try {
            android.os.Bundle extra = new android.os.Bundle();
            extra.putString("line", "SettingsPlus: " + line);
            Diag.accept(ctx, extra);
        } catch (Throwable ignored) {
        }
    }

    static String read(String script, int maxBytes, int waitMs) {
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
                byte[] chunk = new byte[4096];
                java.io.InputStream in = process.getInputStream();
                Thread reader = new Thread(() -> {
                    try {
                        int n;
                        while ((n = in.read(chunk)) >= 0) {
                            buf.write(chunk, 0, n);
                            if (buf.size() >= maxBytes) {
                                break;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }, "s1p-su");
                reader.setDaemon(true);
                reader.start();
                reader.join(Math.max(waitMs, 500));
                process.destroy();
                reader.join(200L);
                String text = buf.toString(java.nio.charset.StandardCharsets.UTF_8.name());
                if (text.length() > 0) {
                    return text;
                }
            } catch (Throwable ignored) {
            }
        }
        return "";
    }

    private static void tell(Context ctx, String pkg, int display) {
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
