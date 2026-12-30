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
        boolean root = wipeRoot("");
        try {
            Intent intent = new Intent(CLEAR);
            intent.setPackage("android");
            intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            ctx.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
        try {
            XposedBridge.log("SettingsPlus: недавние проверка " + (root ? "ушла" : "без root"));
        } catch (Throwable ignored) {
        }
        return root;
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
                if (!pkg.equals(pkgOf(task))) {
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
        String[] names = {"baseActivity", "realActivity", "origActivity", "topActivity"};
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
                } catch (Throwable ignored) {
                }
            }
            type = type.getSuperclass();
        }
        return "";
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
