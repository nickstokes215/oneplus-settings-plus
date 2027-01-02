package ru.nickstokes215.settings1plus;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Журнал модуля. Строки из чужих процессов приходят в это приложение,
 * а при тумблере ещё дописываются в /sdcard/Backup/Settings1+.log.
 */
public final class Diag {

    static final String KEY_FILE = "diag_file";
    private static final Uri URI = Uri.parse("content://ru.nickstokes215.settings1plus.prefs");
    private static final ThreadLocal<Boolean> BUSY = new ThreadLocal<Boolean>();
    private static boolean hooked;

    private Diag() {
    }

    /** Снимает копию каждой строки SettingsPlus. Вызывать только из хука модуля. */
    public static void install() {
        if (hooked) {
            return;
        }
        hooked = true;
        try {
            XposedBridge.hookAllMethods(XposedBridge.class, "log", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (Boolean.TRUE.equals(BUSY.get()) || param.args == null || param.args.length == 0) {
                        return;
                    }
                    if (!(param.args[0] instanceof String)) {
                        return;
                    }
                    String line = (String) param.args[0];
                    if (line == null || line.indexOf("SettingsPlus") < 0) {
                        return;
                    }
                    final String copy = line;
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
                        @Override
                        public void run() {
                            if (Boolean.TRUE.equals(BUSY.get())) {
                                return;
                            }
                            BUSY.set(Boolean.TRUE);
                            try {
                                ship(copy);
                            } finally {
                                BUSY.set(Boolean.FALSE);
                            }
                        }
                    });
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void ship(String line) {
        if ("1".equals(LiveFlag.get(KEY_FILE, "0"))) {
            append(logFile(), line);
        }
        Context ctx = app();
        if (ctx == null) {
            return;
        }
        Bundle extra = new Bundle();
        extra.putString("line", line);
        try {
            ContentResolver resolver = ctx.getContentResolver();
            if (resolver != null) {
                resolver.call(URI, "diag", null, extra);
            }
        } catch (Throwable ignored) {
        }
    }

    static Bundle accept(Context ctx, Bundle extras) {
        if (ctx == null || extras == null) {
            return null;
        }
        String line = extras.getString("line");
        if (line == null || line.length() == 0) {
            return null;
        }
        if (line.length() > 4000) {
            line = line.substring(0, 4000);
        }
        if (!line.startsWith("[")) {
            String stamp;
            try {
                stamp = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
                        .format(new java.util.Date());
            } catch (Throwable ignored) {
                stamp = "";
            }
            if (stamp.length() > 0) {
                line = "[" + stamp + "] " + line;
            }
        }
        append(new File(ctx.getFilesDir(), "diag.log"), line);
        try {
            android.content.SharedPreferences prefs = ctx.getSharedPreferences(TargetStore.PREF, Context.MODE_PRIVATE);
            String prev = prefs.getString("diag_tail", "");
            if (prev == null) {
                prev = "";
            }
            String next = prev + line + "\n";
            if (next.length() > 24000) {
                next = next.substring(next.length() - 18000);
            }
            prefs.edit().putString("diag_tail", next).commit();
        } catch (Throwable ignored) {
        }
        if ("1".equals(ctx.getSharedPreferences(TargetStore.PREF, Context.MODE_PRIVATE)
                .getString(KEY_FILE, "0"))) {
            append(logFile(), line);
        }
        return new Bundle();
    }

    public static String read(Context ctx) {
        String inner = readFile(ctx == null ? null : new File(ctx.getFilesDir(), "diag.log"));
        String outer = readFile(logFile());
        String legacy = readFile(legacyFile());
        if (legacy.length() > outer.length()) {
            outer = legacy;
        }
        String best = outer.length() > inner.length() ? outer : inner;
        if (ctx != null) {
            try {
                String tail = ctx.getSharedPreferences(TargetStore.PREF, Context.MODE_PRIVATE)
                        .getString("diag_tail", "");
                if (tail != null && tail.length() > best.length()) {
                    best = tail;
                }
            } catch (Throwable ignored) {
            }
        }
        return best;
    }

    public static void clear(Context ctx) {
        wipe(ctx == null ? null : new File(ctx.getFilesDir(), "diag.log"));
        wipe(logFile());
        wipe(new File("/sdcard/Backup", "Settings1+.old.log"));
        wipe(legacyFile());
        wipe(new File(legacyFile().getParentFile(), "Settings1+.old.log"));
        if (ctx != null) {
            try {
                ctx.getSharedPreferences(TargetStore.PREF, Context.MODE_PRIVATE)
                        .edit().remove("diag_tail").commit();
            } catch (Throwable ignored) {
            }
        }
    }

    private static Context app() {
        try {
            Object value = Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
            if (value instanceof Context) {
                return (Context) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    static File logFile() {
        return new File("/sdcard/Backup", "Settings1+.log");
    }

    /** Старый путь. Читается, если новый файл ещё пуст, чтобы прошлый журнал не пропал. */
    private static File legacyFile() {
        File dir;
        try {
            dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        } catch (Throwable t) {
            dir = new File("/sdcard/Download");
        }
        if (dir == null) {
            dir = new File("/sdcard/Download");
        }
        return new File(dir, "Settings1+.log");
    }

    /** Шапка терминала: кто из четырёх процессов реально поднял модуль и где последний хук упал. */
    public static String scopeHead(String log) {
        String text = log == null ? "" : log;
        String[] keys = new String[] {
                "android (system_server)", "Settings", "SystemUI", "Launcher"
        };
        StringBuilder sb = new StringBuilder();
        sb.append("Процессы LSPosed\n");
        for (int i = 0; i < keys.length; i++) {
            boolean on = text.contains("LSPosed подключил " + keys[i]);
            sb.append(on ? "• " : "• нет ");
            sb.append(keys[i]);
            sb.append(on ? " — модуль внутри\n" : " — строки нет\n");
        }
        String crash = "";
        int at = text.lastIndexOf("хук упал");
        if (at >= 0) {
            int start = text.lastIndexOf('\n', at);
            int end = text.indexOf('\n', at);
            crash = text.substring(start < 0 ? 0 : start + 1, end < 0 ? text.length() : end).trim();
        }
        sb.append(crash.length() == 0 ? "Последний упавший хук: нет\n" : "Последний упавший хук: " + crash + "\n");
        int lines = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                lines++;
            }
        }
        if (text.length() > 0 && !text.endsWith("\n")) {
            lines++;
        }
        String now;
        try {
            now = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
                    .format(new java.util.Date());
        } catch (Throwable ignored) {
            now = "";
        }
        sb.append("Строк в журнале: ").append(lines).append('\n');
        sb.append("Файл: /sdcard/Backup/Settings1+.log\n");
        sb.append("Копия в приложении: diag.log\n");
        if (now.length() > 0) {
            sb.append("Шапка на: ").append(now).append('\n');
        }
        sb.append("———\n");
        return sb.toString();
    }

    /** Короткая сводка вместо сырого журнала. Шум двухсекундного счётчика выкинут. */
    public static String digest(Context ctx, String log) {
        String text = log == null ? "" : log;
        StringBuilder sb = new StringBuilder();
        sb.append(scopeHead(text));
        if (ctx != null) {
            boolean on = WatchdogControl.enabled(ctx);
            String mode = TargetStore.get(ctx, WatchdogControl.KEY_MODE, WatchdogControl.MODE_LSPOSED);
            String status = TargetStore.get(ctx, WatchdogControl.KEY_STATUS, "");
            String action = TargetStore.get(ctx, WatchdogControl.KEY_ACTION, "");
            long beat = 0L;
            try {
                beat = Long.parseLong(TargetStore.get(ctx, WatchdogControl.KEY_BEAT, "0"));
            } catch (Throwable ignored) {
            }
            long age = beat <= 0L ? -1L : Math.max(0L, (System.currentTimeMillis() - beat) / 1000L);
            sb.append("Сторож: ").append(on ? "включён" : "выключен");
            sb.append(", режим ").append(mode);
            sb.append(", статус ").append(status.length() == 0 ? "нет" : status);
            sb.append(", пульс ");
            sb.append(age < 0L ? "нет" : age + " с");
            sb.append('\n');
            sb.append("Действие: ").append(action.length() == 0 ? "нет" : action).append('\n');
            String play = TargetStore.get(ctx, PlayProtect.KEY_LAST, "");
            sb.append("Play Защита: ").append(play.length() == 0 ? "событий нет" : play).append('\n');
        }
        sb.append("Последние строки\n");
        String[] lines = text.split("\n");
        java.util.ArrayList<String> keep = new java.util.ArrayList<String>();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.length() == 0) {
                continue;
            }
            if (line.indexOf("счётчик 2с") >= 0 || line.indexOf("назад жду") >= 0) {
                continue;
            }
            keep.add(line);
        }
        int from = Math.max(0, keep.size() - 24);
        if (keep.isEmpty()) {
            sb.append("полезных строк нет\n");
        }
        for (int i = from; i < keep.size(); i++) {
            sb.append(keep.get(i)).append('\n');
        }
        return sb.toString();
    }

    private static void append(File file, String line) {
        if (file == null || line == null) {
            return;
        }
        synchronized (Diag.class) {
            try {
                File parent = file.getParentFile();
                if (parent != null && !parent.exists()) {
                    parent.mkdirs();
                }
                rotate(file);
                FileOutputStream out = new FileOutputStream(file, true);
                out.write(line.getBytes(StandardCharsets.UTF_8));
                if (!line.endsWith("\n")) {
                    out.write('\n');
                }
                out.close();
            } catch (Throwable ignored) {
            }
        }
    }

    /** Хвост остаётся. Начало уходит в соседний файл, текущий не затирается на каждой строке. */
    private static void rotate(File file) throws Exception {
        if (!file.exists() || file.length() < 2_000_000L) {
            return;
        }
        File old = new File(file.getParentFile(), file.getName().endsWith(".log")
                ? file.getName().replace(".log", ".old.log") : file.getName() + ".old");
        if (old.exists()) {
            old.delete();
        }
        file.renameTo(old);
    }

    private static String readFile(File file) {
        if (file == null || !file.exists()) {
            return "";
        }
        try {
            long size = file.length();
            int take = (int) Math.min(size, 120_000L);
            FileInputStream in = new FileInputStream(file);
            if (size > take) {
                in.skip(size - take);
            }
            byte[] buf = new byte[take];
            int got = 0;
            while (got < take) {
                int n = in.read(buf, got, take - got);
                if (n < 0) {
                    break;
                }
                got += n;
            }
            in.close();
            String text = new String(buf, 0, got, StandardCharsets.UTF_8);
            int cut = text.indexOf('\n');
            if (size > take && cut >= 0 && cut < text.length() - 1) {
                text = text.substring(cut + 1);
            }
            return text;
        } catch (Throwable t) {
            return "";
        }
    }

    private static void wipe(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        try {
            file.delete();
        } catch (Throwable ignored) {
        }
    }
}
