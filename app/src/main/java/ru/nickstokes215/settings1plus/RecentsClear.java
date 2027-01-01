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
    private static Context host;

    private RecentsClear() {
    }

    /** Процесс android. Приём загрузки и команд с экрана модуля. */
    public static void install(Context ctx) {
        if (armed || ctx == null) {
            return;
        }
        armed = true;
        host = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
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
        int gone = 0;
        try {
            gone = forgetLocal(pkg);
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: карточка local " + t.getClass().getSimpleName());
        }
        if (gone == 0) {
            gone = forgetBinder(pkg);
        }
        askCard(pkg);
        if (gone > 0) {
            XposedBridge.log("SettingsPlus: карточка снята " + pkg + " ×" + gone);
            return;
        }
        XposedBridge.log("SettingsPlus: карточка жду root " + pkg);
    }

    /** Снятие прямо из системного сервера, без su. Список недавних лежит в ActivityTaskManagerService. */
    private static int forgetLocal(String pkg) throws Throwable {
        Class<?> local = Class.forName("com.android.server.LocalServices");
        Class<?> atmsClass = Class.forName("com.android.server.wm.ActivityTaskManagerService");
        Object atms = local.getMethod("getService", Class.class).invoke(null, atmsClass);
        if (atms == null) {
            XposedBridge.log("SettingsPlus: карточка local нет службы");
            return 0;
        }
        Object recent = null;
        Class<?> type = atms.getClass();
        while (type != null && type != Object.class && recent == null) {
            java.lang.reflect.Field[] fields = type.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                if (fields[i].getType().getName().contains("RecentTasks")) {
                    fields[i].setAccessible(true);
                    recent = fields[i].get(atms);
                    break;
                }
            }
            type = type.getSuperclass();
        }
        if (recent == null) {
            XposedBridge.log("SettingsPlus: карточка local нет списка");
            return 0;
        }
        java.util.ArrayList<Object> tasks = new java.util.ArrayList<Object>();
        try {
            Object raw = recent.getClass().getMethod("getRawTasks").invoke(recent);
            if (raw instanceof List) {
                tasks.addAll((List<?>) raw);
            }
        } catch (Throwable ignored) {
        }
        if (tasks.isEmpty()) {
            Class<?> box = recent.getClass();
            while (box != null && box != Object.class && tasks.isEmpty()) {
                java.lang.reflect.Field[] fields = box.getDeclaredFields();
                for (int i = 0; i < fields.length; i++) {
                    if (!fields[i].getName().toLowerCase(java.util.Locale.ROOT).contains("task")) {
                        continue;
                    }
                    fields[i].setAccessible(true);
                    Object raw = fields[i].get(recent);
                    if (raw instanceof List) {
                        tasks.addAll((List<?>) raw);
                    }
                }
                box = box.getSuperclass();
            }
        }
        int gone = 0;
        for (int i = 0; i < tasks.size(); i++) {
            Object task = tasks.get(i);
            if (task == null || !taskHit(task, pkg)) {
                continue;
            }
            boolean removed = false;
            java.lang.reflect.Method[] methods = recent.getClass().getMethods();
            for (int m = 0; m < methods.length; m++) {
                if (!"remove".equals(methods[m].getName())) {
                    continue;
                }
                Class<?>[] params = methods[m].getParameterTypes();
                if (params.length == 1 && params[0].isInstance(task)) {
                    methods[m].invoke(recent, task);
                    removed = true;
                    break;
                }
            }
            if (!removed) {
                int id = taskId(task);
                if (id >= 0) {
                    Class<?> atm = Class.forName("android.app.ActivityTaskManager");
                    Object service = atm.getMethod("getService").invoke(null);
                    service.getClass().getMethod("removeTask", int.class).invoke(service, Integer.valueOf(id));
                    removed = true;
                }
            }
            if (removed) {
                gone++;
            }
        }
        XposedBridge.log("SettingsPlus: карточка local всего " + tasks.size() + " снято " + gone + " " + pkg);
        return gone;
    }

    private static boolean taskHit(Object task, String pkg) {
        if (String.valueOf(task).contains(pkg)) {
            return true;
        }
        String[] names = {"intent", "mCallingPackage", "affinity", "origActivity", "realActivity", "mOrigActivity"};
        Class<?> type = task.getClass();
        while (type != null && type != Object.class) {
            for (int i = 0; i < names.length; i++) {
                try {
                    java.lang.reflect.Field field = type.getDeclaredField(names[i]);
                    field.setAccessible(true);
                    Object value = field.get(task);
                    if (value != null && String.valueOf(value).contains(pkg)) {
                        return true;
                    }
                } catch (Throwable ignored) {
                }
            }
            type = type.getSuperclass();
        }
        return false;
    }

    private static void askCard(String pkg) {
        if (host == null || pkg == null || pkg.length() == 0) {
            return;
        }
        try {
            Intent intent = new Intent("ru.nickstokes215.settings1plus.ROOT_CMD");
            intent.setPackage("ru.nickstokes215.settings1plus");
            intent.putExtra("kind", "card");
            intent.putExtra("pkg", pkg);
            intent.addFlags(0x00000020);
            host.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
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
        long token = android.os.Binder.clearCallingIdentity();
        try {
            Class<?> atm = Class.forName("android.app.ActivityTaskManager");
            Object service = atm.getMethod("getService").invoke(null);
            java.util.ArrayList<Object> tasks = new java.util.ArrayList<Object>();
            int[] flags = {0, 2, 1};
            int[] users = {0, -2};
            for (int f = 0; f < flags.length; f++) {
                for (int u = 0; u < users.length; u++) {
                    try {
                        Object raw = service.getClass().getMethod("getRecentTasks", int.class, int.class, int.class)
                                .invoke(service, Integer.valueOf(50), Integer.valueOf(flags[f]), Integer.valueOf(users[u]));
                        tasks.addAll(asList(raw));
                    } catch (Throwable ignored) {
                    }
                }
            }
            try {
                Object raw = null;
                java.lang.reflect.Method[] methods = service.getClass().getMethods();
                for (int i = 0; i < methods.length; i++) {
                    Class<?>[] params = methods[i].getParameterTypes();
                    if (!"getTasks".equals(methods[i].getName()) || params.length < 1 || params[0] != int.class) {
                        continue;
                    }
                    if (params.length == 1) {
                        raw = methods[i].invoke(service, Integer.valueOf(20));
                    } else if (params.length == 2) {
                        raw = methods[i].invoke(service, Integer.valueOf(20), Boolean.FALSE);
                    } else {
                        raw = methods[i].invoke(service, Integer.valueOf(20), Boolean.FALSE, Boolean.FALSE);
                    }
                    break;
                }
                if (raw instanceof List) {
                    tasks.addAll((List<?>) raw);
                } else {
                    tasks.addAll(asList(raw));
                }
            } catch (Throwable ignored) {
            }
            java.util.HashSet<Integer> seen = new java.util.HashSet<Integer>();
            for (int i = 0; i < tasks.size(); i++) {
                Object task = tasks.get(i);
                String found = pkgOf(task);
                if (!pkg.equals(found) && !String.valueOf(task).contains(pkg)) {
                    continue;
                }
                int id = taskId(task);
                if (id < 0 || !seen.add(Integer.valueOf(id))) {
                    continue;
                }
                try {
                    service.getClass().getMethod("removeTask", int.class).invoke(service, Integer.valueOf(id));
                    gone++;
                } catch (Throwable t) {
                    XposedBridge.log("SettingsPlus: карточка снять " + id + " " + t.getClass().getSimpleName());
                }
            }
            XposedBridge.log("SettingsPlus: карточка список " + tasks.size() + " снято " + gone + " " + pkg);
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: карточка api " + t.getClass().getSimpleName());
        } finally {
            android.os.Binder.restoreCallingIdentity(token);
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

    private static java.util.List<?> asList(Object raw) {
        if (raw instanceof List) {
            return (List<?>) raw;
        }
        if (raw == null) {
            return java.util.Collections.emptyList();
        }
        try {
            Object list = raw.getClass().getMethod("getList").invoke(raw);
            if (list instanceof List) {
                return (List<?>) list;
            }
        } catch (Throwable ignored) {
        }
        return java.util.Collections.emptyList();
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
            pick = "dumpsys activity recents 2>/dev/null | awk -v p='" + safe + "' '"
                    + " /taskId=/ { t=$0; sub(/.*taskId=/, \"\", t); sub(/[^0-9].*/, \"\", t); if (t ~ /^[0-9]+$/) id=t }"
                    + " /Task\\{/ { t=$0; if (t ~ /#[0-9]+/) { sub(/.*#/, \"\", t); sub(/[^0-9].*/, \"\", t); if (t ~ /^[0-9]+$/) id=t } }"
                    + " index($0, p) && id ~ /^[0-9]+$/ { print id }'";
        }
        String script = "n=0\nfor id in $(" + pick + " | sort -u); do\n"
                + "am task remove \"$id\"\n"
                + "cmd activity remove-task \"$id\"\n"
                + "n=$((n+1))\n"
                + "done\necho REMOVED:$n\nexit\n";
        String out = RootCmd.read(script, 12000, 8000);
        try {
            XposedBridge.log("SettingsPlus: карточка root " + out.replace('\n', ' ').trim());
        } catch (Throwable ignored) {
            // В процессе самого модуля XposedBridge нет. Команда root от этого не зависит.
        }
        return out.contains("REMOVED:") && !out.contains("REMOVED:0");
    }

    private static boolean launcherOn;

    /** Лаунчер имеет право снимать карточки. Системный сервер часто видит чужой uid и молча отказывает. */
    static void watchLauncher(Context ctx) {
        if (launcherOn || ctx == null) {
            return;
        }
        launcherOn = true;
        try {
            IntentFilter filter = new IntentFilter(FORGET);
            ctx.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) {
                        return;
                    }
                    String pkg = intent.getStringExtra("pkg");
                    if (pkg == null || pkg.length() == 0) {
                        return;
                    }
                    int gone = launcherRemove(context, pkg);
                    XposedBridge.log("SettingsPlus: лаунчер карточка " + pkg + " ×" + gone);
                }
            }, filter, Context.RECEIVER_EXPORTED);
        } catch (Throwable t) {
            launcherOn = false;
            XposedBridge.log("SettingsPlus: лаунчер приём " + t.getClass().getSimpleName());
        }
    }

    /** Открытые карточки лаунчера снимаются жестом, даже если системный сервер задачу не отдаёт. */
    private static int dismissOpen(Context ctx, String pkg) {
        if (ctx == null || pkg == null) {
            return 0;
        }
        try {
            Class<?> launcherClass = Class.forName("com.android.launcher3.Launcher");
            Object launcher = null;
            java.lang.reflect.Method[] methods = launcherClass.getMethods();
            for (int i = 0; i < methods.length; i++) {
                if ("getLauncher".equals(methods[i].getName()) && methods[i].getParameterTypes().length == 1) {
                    launcher = methods[i].invoke(null, ctx);
                    break;
                }
            }
            if (launcher == null) {
                return 0;
            }
            Object panel = null;
            try {
                panel = launcher.getClass().getMethod("getOverviewPanel").invoke(launcher);
            } catch (Throwable ignored) {
            }
            if (!(panel instanceof android.view.ViewGroup)) {
                return 0;
            }
            return dismissIn((android.view.ViewGroup) panel, pkg, 0);
        } catch (Throwable t) {
            return 0;
        }
    }

    private static int dismissIn(android.view.ViewGroup group, String pkg, int depth) {
        if (group == null || depth > 6) {
            return 0;
        }
        int gone = 0;
        for (int i = 0; i < group.getChildCount(); i++) {
            android.view.View child = group.getChildAt(i);
            String name = child.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("taskview")) {
                String blob = String.valueOf(child);
                try {
                    Object task = child.getClass().getMethod("getTask").invoke(child);
                    if (task != null) {
                        blob = blob + " " + task;
                    }
                } catch (Throwable ignored) {
                }
                if (blob.contains(pkg)) {
                    try {
                        child.getClass().getMethod("dismissTask").invoke(child);
                        gone++;
                        continue;
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (child instanceof android.view.ViewGroup) {
                gone += dismissIn((android.view.ViewGroup) child, pkg, depth + 1);
            }
        }
        return gone;
    }

    private static int launcherRemove(Context ctx, String pkg) {
        int swiped = dismissOpen(ctx, pkg);
        if (swiped > 0) {
            return swiped;
        }
        String[] wrappers = {
                "com.android.systemui.shared.system.ActivityManagerWrapper",
                "com.android.quickstep.SystemUiProxy"
        };
        for (int i = 0; i < wrappers.length; i++) {
            try {
                Class<?> type = Class.forName(wrappers[i]);
                Object inst = type.getMethod("getInstance").invoke(null);
                if (inst == null) {
                    continue;
                }
                java.lang.reflect.Method remove = null;
                java.lang.reflect.Method[] methods = type.getMethods();
                for (int m = 0; m < methods.length; m++) {
                    Class<?>[] params = methods[m].getParameterTypes();
                    if ("removeTask".equals(methods[m].getName()) && params.length == 1 && params[0] == int.class) {
                        remove = methods[m];
                        break;
                    }
                }
                if (remove == null) {
                    continue;
                }
                int gone = 0;
                int id = taskFromWrapper(inst, pkg);
                if (id >= 0) {
                    remove.invoke(inst, Integer.valueOf(id));
                    gone++;
                }
                if (gone > 0) {
                    return gone;
                }
            } catch (Throwable ignored) {
            }
        }
        return forgetBinder(pkg);
    }

    private static int taskFromWrapper(Object inst, String pkg) {
        try {
            java.lang.reflect.Method[] methods = inst.getClass().getMethods();
            for (int i = 0; i < methods.length; i++) {
                String name = methods[i].getName();
                if (!"getRecentTasks".equals(name) && !"getTasks".equals(name)) {
                    continue;
                }
                Class<?>[] params = methods[i].getParameterTypes();
                if (params.length < 1 || params[0] != int.class) {
                    continue;
                }
                Object raw;
                if (params.length == 1) {
                    raw = methods[i].invoke(inst, Integer.valueOf(30));
                } else if (params.length == 2 && params[1] == int.class) {
                    raw = methods[i].invoke(inst, Integer.valueOf(30), Integer.valueOf(0));
                } else {
                    continue;
                }
                if (!(raw instanceof List) && asList(raw).isEmpty()) {
                    continue;
                }
                List<?> tasks = raw instanceof List ? (List<?>) raw : asList(raw);
                for (int t = 0; t < tasks.size(); t++) {
                    Object task = tasks.get(t);
                    if (!pkg.equals(pkgOf(task)) && !String.valueOf(task).contains(pkg)) {
                        continue;
                    }
                    int id = taskId(task);
                    if (id >= 0) {
                        return id;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }
}
