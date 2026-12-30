package ru.nickstokes215.settings1plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;

import java.util.List;

import de.robv.android.xposed.XposedBridge;

/**
 * Штатная кнопка «Закрыть все» в недавних. При загрузке и по проверке без перезагрузки.
 * Одну карточку после закрытия кнопкой «Назад» снимает forget.
 */
public final class RecentsClear {

    static final String KEY = "recents_boot";
    static final String CLEAR = "ru.nickstokes215.settings1plus.CLEAR_RECENTS";
    static final String FORGET = "ru.nickstokes215.settings1plus.FORGET_PKG";
    private static boolean armed;

    private RecentsClear() {
    }

    /** Процесс android. Приём загрузки и команд с экрана модуля. */
    public static void install(Context ctx) {
        if (armed || ctx == null) {
            return;
        }
        armed = true;
        try {
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_BOOT_COMPLETED);
            filter.addAction(CLEAR);
            filter.addAction(FORGET);
            ctx.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null || intent.getAction() == null) {
                        return;
                    }
                    String action = intent.getAction();
                    if (FORGET.equals(action)) {
                        forget(intent.getStringExtra("pkg"));
                        return;
                    }
                    if (CLEAR.equals(action)) {
                        wipe("кнопка");
                        return;
                    }
                    if (!"1".equals(LiveFlag.get(KEY, "0"))) {
                        return;
                    }
                    new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            wipe("загрузка");
                        }
                    }, 12000L);
                }
            }, filter, Context.RECEIVER_EXPORTED);
            XposedBridge.log("SettingsPlus: недавние слушают загрузку");
        } catch (Throwable t) {
            armed = false;
            XposedBridge.log("SettingsPlus: недавние приём " + t.getClass().getSimpleName());
        }
    }

    /** Из самого приложения, без перезагрузки. Сначала root, затем запрос в системный сервер. */
    static boolean wipeFromApp(Context ctx) {
        wipeRoot("");
        try {
            Intent intent = new Intent(CLEAR);
            intent.setPackage("android");
            intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            ctx.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
        return true;
    }

    static void wipe(String why) {
        if (wipeBinder()) {
            XposedBridge.log("SettingsPlus: недавние очищены, " + why);
            return;
        }
        if (wipeRoot("")) {
            XposedBridge.log("SettingsPlus: недавние очищены через root, " + why);
            return;
        }
        XposedBridge.log("SettingsPlus: недавние не очистились, " + why);
    }

    static void forget(String pkg) {
        if (pkg == null || pkg.length() == 0) {
            return;
        }
        int gone = forgetBinder(pkg);
        if (gone == 0) {
            gone = forgetShell(pkg);
        }
        if (gone > 0) {
            XposedBridge.log("SettingsPlus: карточка снята " + pkg + " ×" + gone);
            return;
        }
        if (wipeRoot(pkg)) {
            XposedBridge.log("SettingsPlus: карточка снята через root " + pkg);
            return;
        }
        XposedBridge.log("SettingsPlus: карточка осталась " + pkg);
    }

    private static boolean wipeBinder() {
        try {
            Class<?> atm = Class.forName("android.app.ActivityTaskManager");
            Object service = atm.getMethod("getService").invoke(null);
            service.getClass().getMethod("removeAllVisibleRecentTasks").invoke(service);
            return true;
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: недавние api " + t.getClass().getSimpleName());
            return false;
        }
    }

    private static int forgetBinder(String pkg) {
        int gone = 0;
        try {
            Class<?> atm = Class.forName("android.app.ActivityTaskManager");
            Object service = atm.getMethod("getService").invoke(null);
            Object raw = null;
            try {
                raw = service.getClass().getMethod("getRecentTasks", int.class, int.class, int.class)
                        .invoke(service, Integer.valueOf(40), Integer.valueOf(0), Integer.valueOf(0));
            } catch (Throwable ignored) {
            }
            if (!(raw instanceof List)) {
                return 0;
            }
            List<?> tasks = (List<?>) raw;
            for (int i = 0; i < tasks.size(); i++) {
                Object task = tasks.get(i);
                String found = pkgOf(task);
                if (!pkg.equals(found) && !String.valueOf(task).contains(pkg)) {
                    continue;
                }
                int id = taskId(task);
                if (id < 0) {
                    continue;
                }
                try {
                    service.getClass().getMethod("removeTask", int.class).invoke(service, Integer.valueOf(id));
                    gone++;
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: карточка api " + t.getClass().getSimpleName());
        }
        return gone;
    }

    private static String pkgOf(Object task) {
        if (task == null) {
            return "";
        }
        String[] names = {"baseIntent", "baseActivity", "realActivity", "origActivity", "topActivity"};
        Class<?> type = task.getClass();
        while (type != null && type != Object.class) {
            for (int i = 0; i < names.length; i++) {
                try {
                    java.lang.reflect.Field field = type.getDeclaredField(names[i]);
                    field.setAccessible(true);
                    Object value = field.get(task);
                    if (value instanceof android.content.ComponentName) {
                        String pkg = ((android.content.ComponentName) value).getPackageName();
                        if (pkg != null) {
                            return pkg;
                        }
                    }
                    if (value instanceof android.content.Intent) {
                        android.content.Intent intent = (android.content.Intent) value;
                        if (intent.getComponent() != null && intent.getComponent().getPackageName() != null) {
                            return intent.getComponent().getPackageName();
                        }
                        if (intent.getPackage() != null) {
                            return intent.getPackage();
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            type = type.getSuperclass();
        }
        return "";
    }

    /** dumpsys из системного сервера, без su. Номер берётся внутри Task{ }. */
    private static int forgetShell(String pkg) {
        String text = execOut("dumpsys", "activity", "recents");
        if (text.length() == 0) {
            return 0;
        }
        int gone = 0;
        int at = 0;
        while (at >= 0 && at < text.length()) {
            int start = text.indexOf("Task{", at);
            if (start < 0) {
                break;
            }
            int end = text.indexOf('}', start);
            if (end < 0) {
                break;
            }
            String chunk = text.substring(start, end);
            at = end + 1;
            if (!chunk.contains(pkg)) {
                continue;
            }
            java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("#(\\d+)").matcher(chunk);
            if (!matcher.find()) {
                continue;
            }
            String id = matcher.group(1);
            execOut("am", "task", "remove", id);
            execOut("cmd", "activity", "remove-task", id);
            gone++;
        }
        return gone;
    }

    private static String execOut(String... cmd) {
        try {
            Process process = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            java.io.InputStream in = process.getInputStream();
            byte[] buf = new byte[180000];
            int got = 0;
            while (got < buf.length) {
                int n = in.read(buf, got, Math.min(4096, buf.length - got));
                if (n < 0) {
                    break;
                }
                got += n;
            }
            process.waitFor(4, java.util.concurrent.TimeUnit.SECONDS);
            return new String(buf, 0, got, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return "";
        }
    }

    private static int taskId(Object task) {
        String[] names = {"taskId", "persistentId", "id"};
        Class<?> type = task.getClass();
        while (type != null && type != Object.class) {
            for (int i = 0; i < names.length; i++) {
                try {
                    java.lang.reflect.Field field = type.getDeclaredField(names[i]);
                    field.setAccessible(true);
                    Object value = field.get(task);
                    if (value instanceof Integer) {
                        return ((Integer) value).intValue();
                    }
                } catch (Throwable ignored) {
                }
            }
            type = type.getSuperclass();
        }
        return -1;
    }

    /** Номер задачи берётся из Task{#}, не из порядкового Recent #0. */
    private static boolean wipeRoot(String pkg) {
        String pick;
        if (pkg == null || pkg.length() == 0) {
            pick = "dumpsys activity recents 2>/dev/null | grep -oE 'Task\\{[^}]*' | grep -oE '#[0-9]+' | tr -d '#'";
        } else {
            String safe = RootCmd.clean(pkg);
            pick = "dumpsys activity recents 2>/dev/null | grep -F '" + safe
                    + "' | sed -n 's/.*Task{[^#]*#\\([0-9][0-9]*\\).*/\\1/p'";
        }
        String script = "for id in $(" + pick + " | sort -u); do\n"
                + "am task remove \"$id\"\n"
                + "cmd activity remove-task \"$id\"\n"
                + "done\nexit\n";
        return RootCmd.run(script);
    }
}
