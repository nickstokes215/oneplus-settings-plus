package ru.nickstokes215.settings1plus;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.SystemClock;
import android.widget.Toast;

import java.lang.reflect.Method;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Тост или маскировка, если открыто приложение из списка, а пользовательский VPN не включён.
 * Системный туннель (uid меньше 10000) тост не глушит. Маскировка гасит приложение и открывает клиент.
 */
public final class VpnToast {

    private static final String DEFAULT =
            "Без VPN это приложение не заработает. Включи VPN и открой его снова.";
    private static long lastAt;
    private static String lastPkg = "";
    private static String waiting = "";
    private static volatile String moved = "";
    private static volatile long movedAt;
    private static boolean hooked;

    private VpnToast() {
    }

    /** Передний план читается опросом задач. Хук loadClass здесь нельзя: он глушит SystemUI. */
    public static void install(ClassLoader loader) {
    }

    public static void tick(Context ctx) {
        if (ctx == null) {
            return;
        }
        String raw = LiveFlag.get("vpn_pkgs", "");
        if (raw.trim().length() == 0) {
            waiting = "";
            return;
        }
        boolean mask = "1".equals(LiveFlag.get("vpn_mask", "0"));
        if (mask && waiting.length() > 0 && vpnOn(ctx)) {
            if (gate) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            if (now - lastAt < Math.max(delayMs(), 2000)) {
                return;
            }
            lastAt = now;
            gate = true;
            final String back = waiting;
            final Context host = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        int sec = delayMs() / 1000;
                        String hosts = LiveFlag.get("vpn_ping", "").trim();
                        String when = LiveFlag.get("vpn_ping_when", "both");
                        boolean doPing = hosts.length() > 0 && !"front".equals(when);
                        if (sec > 0) {
                            say(host, doPing
                                    ? "Жду " + sec + " с, затем проверяю " + firstHost(hosts) + "."
                                    : "Жду " + sec + " с.");
                        } else if (doPing) {
                            say(host, "Проверяю " + firstHost(hosts) + ".");
                        }
                        pause();
                        if (doPing) {
                            String bad = pingFail();
                            if (bad.length() > 0) {
                                say(host, "«" + bad + "» не отвечает. Выбери другую страну в VPN.");
                                de.robv.android.xposed.XposedBridge.log("SettingsPlus: пинг молчит " + bad);
                                return;
                            }
                            say(host, "«" + firstHost(hosts) + "» отвечает.");
                            de.robv.android.xposed.XposedBridge.log("SettingsPlus: пинг отвечает " + firstHost(hosts));
                        }
                        waiting = "";
                        ask(host, "", back);
                        say(host, "VPN включён. Снова открываю «" + label(host, back) + "».");
                    } finally {
                        gate = false;
                    }
                }
            }, "s1p-vpn-back").start();
            return;
        }
        String pkg = front(ctx);
        if (pkg.length() == 0 || !listed(raw, pkg) || !safe(pkg)) {
            if (!pkg.equals(lastPkg)) {
                lastPkg = pkg;
            }
            return;
        }
        lastPkg = pkg;
        if (vpnOn(ctx)) {
            pingFront(ctx, pkg);
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (mask) {
            if (pkg.equals(client())) {
                return;
            }
            if (pkg.equals(waiting) && now - lastAt < 8000L) {
                return;
            }
            waiting = pkg;
            lastAt = now;
            ask(ctx, pkg, client());
            return;
        }
        if (now - lastAt < 7000L) {
            return;
        }
        lastAt = now;
        String text = LiveFlag.get("vpn_toast", "").trim();
        if (text.length() == 0) {
            text = DEFAULT;
        }
        say(ctx, text);
    }

    private static String lastPingPkg = "";
    private static long lastPingAt;

    /** Приложение уже на экране и VPN включён. Один раз на появление, не каждую секунду. */
    private static void pingFront(Context ctx, String pkg) {
        String when = LiveFlag.get("vpn_ping_when", "both");
        if ("back".equals(when)) {
            return;
        }
        String hosts = LiveFlag.get("vpn_ping", "").trim();
        if (hosts.length() == 0 || gate) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (pkg.equals(lastPingPkg) && now - lastPingAt < 25000L) {
            return;
        }
        lastPingPkg = pkg;
        lastPingAt = now;
        gate = true;
        final Context host = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        final String list = hosts;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    int sec = delayMs() / 1000;
                    say(host, sec > 0
                            ? "Жду " + sec + " с, затем проверяю " + firstHost(list) + "."
                            : "Проверяю " + firstHost(list) + ".");
                    pause();
                    String bad = pingFail();
                    if (bad.length() > 0) {
                        say(host, "«" + bad + "» не отвечает. Выбери другую страну в VPN.");
                        de.robv.android.xposed.XposedBridge.log("SettingsPlus: пинг молчит " + bad);
                    } else {
                        say(host, "«" + firstHost(list) + "» отвечает.");
                        de.robv.android.xposed.XposedBridge.log("SettingsPlus: пинг отвечает " + firstHost(list));
                    }
                } finally {
                    gate = false;
                }
            }
        }, "s1p-vpn-ping").start();
    }

    private static String firstHost(String raw) {
        if (raw == null) {
            return "";
        }
        String[] parts = raw.split("[,;\\s]+");
        for (int i = 0; i < parts.length; i++) {
            String host = parts[i].trim();
            if (host.matches("[A-Za-z0-9._-]{1,80}")) {
                return host;
            }
        }
        return raw.trim();
    }

    private static volatile boolean gate;

    private static int delayMs() {
        try {
            int sec = Integer.parseInt(LiveFlag.get("vpn_delay", "2"));
            if (sec < 0) {
                sec = 0;
            }
            if (sec > 8) {
                sec = 8;
            }
            return sec * 1000;
        } catch (Throwable t) {
            return 2000;
        }
    }

    private static void pause() {
        int ms = delayMs();
        if (ms <= 0) {
            return;
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    /** Пустая строка, если все адреса ответили или список пуст. Иначе первый молчащий адрес. */
    private static String pingFail() {
        String raw = LiveFlag.get("vpn_ping", "").trim();
        if (raw.length() == 0) {
            return "";
        }
        String[] parts = raw.split("[,;\\s]+");
        for (int i = 0; i < parts.length; i++) {
            String host = parts[i].trim();
            if (!host.matches("[A-Za-z0-9._-]{1,80}")) {
                continue;
            }
            if (!ping(host)) {
                return host;
            }
        }
        return "";
    }

    private static boolean ping(String host) {
        String out = RootCmd.read("ping -c 1 -W 3 " + host + "\nexit\n", 8000, 6000);
        if (out.contains("bytes from") || out.contains("1 received") || out.contains("ttl=")) {
            return true;
        }
        try {
            Process process = new ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "2", host)
                    .redirectErrorStream(true).start();
            boolean done = process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS);
            return done && process.exitValue() == 0;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean copyThis(String pkg) {
        if (!"1".equals(LiveFlag.get("vpn_copy", "1"))) {
            return false;
        }
        String raw = LiveFlag.get("vpn_copy_pkgs", "").trim();
        if (raw.length() == 0) {
            return true;
        }
        return listed(raw, pkg);
    }

    private static void say(Context ctx, String text) {
        try {
            KillBack.say(ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx, text);
        } catch (Throwable ignored) {
        }
    }

    private static String label(Context ctx, String pkg) {
        if (pkg == null || pkg.length() == 0) {
            return "";
        }
        try {
            android.content.pm.PackageManager pm = ctx.getPackageManager();
            CharSequence name = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
            if (name != null && name.toString().trim().length() > 0) {
                return name.toString();
            }
        } catch (Throwable ignored) {
        }
        return pkg;
    }

    private static void ask(Context ctx, String kill, String open) {
        final String stop = kill == null ? "" : kill;
        final String start = open == null ? "" : open;
        final Context host = ctx;
        new Thread(new Runnable() {
            @Override
            public void run() {
                if (stop.length() > 0 && copyThis(stop)) {
                    String typed = InputGrab.pull(host);
                    if (typed.length() > 0) {
                        InputGrab.copy(host, typed);
                        say(host, "Строка скопирована.");
                    } else {
                        say(host, "Строку не удалось скопировать. Включи службу «Строка ввода» в спецвозможностях.");
                    }
                }
                int sec = delayMs() / 1000;
                if (sec > 0 && stop.length() > 0) {
                    say(host, "Жду " + sec + " с.");
                    pause();
                }
                if (stop.length() > 0 && host != null) {
                    say(host, "«" + label(host, stop) + "» закрыто: VPN не включён. Открываю «"
                            + label(host, start) + "».");
                }
                StringBuilder script = new StringBuilder();
                String safeStop = RootCmd.clean(stop);
                String safeOpen = RootCmd.clean(start);
                if (safeStop.length() > 0) {
                    script.append("am force-stop ").append(safeStop).append('\n');
                    if (sec > 0) {
                        script.append("sleep ").append(sec).append('\n');
                    }
                }
                if (safeOpen.length() > 0) {
                    script.append("am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p ")
                            .append(safeOpen).append('\n');
                }
                if (script.length() == 0) {
                    return;
                }
                script.append("exit\n");
                RootCmd.run(script.toString());
            }
        }, "s1p-vpn").start();
    }

    private static String client() {
        String raw = LiveFlag.get("vpn_client", "").trim();
        if (raw.length() == 0) {
            return "com.adguard.vpn";
        }
        int cut = raw.indexOf('\n');
        if (cut > 0) {
            raw = raw.substring(0, cut);
        }
        cut = raw.indexOf(',');
        if (cut > 0) {
            raw = raw.substring(0, cut);
        }
        return raw.trim();
    }

    private static boolean safe(String pkg) {
        if (pkg.equals(client())) {
            return false;
        }
        return !pkg.contains("systemui") && !pkg.contains("launcher")
                && !pkg.equals("android") && !pkg.equals("ru.nickstokes215.settings1plus");
    }

    private static boolean listed(String raw, String pkg) {
        String[] parts = raw.split("[,;\\s]+");
        for (int i = 0; i < parts.length; i++) {
            if (pkg.equals(parts[i].trim())) {
                return true;
            }
        }
        return false;
    }

    private static String front(Context ctx) {
        String live = fromTasks();
        if (live.length() > 0) {
            return live;
        }
        if (moved.length() > 0 && SystemClock.uptimeMillis() - movedAt < 20000L) {
            return moved;
        }
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) {
                return "";
            }
            List<ActivityManager.RunningTaskInfo> tasks = am.getRunningTasks(1);
            if (tasks == null || tasks.isEmpty() || tasks.get(0).topActivity == null) {
                return "";
            }
            return tasks.get(0).topActivity.getPackageName();
        } catch (Throwable t) {
            return "";
        }
    }

    private static String fromTasks() {
        try {
            Class<?> atmClass = Class.forName("android.app.ActivityTaskManager");
            Object atm = atmClass.getMethod("getService").invoke(null);
            if (atm == null) {
                return "";
            }
            Method found = null;
            Method[] methods = atm.getClass().getMethods();
            for (int i = 0; i < methods.length; i++) {
                Class<?>[] params = methods[i].getParameterTypes();
                if ("getTasks".equals(methods[i].getName()) && params.length >= 1 && params[0] == int.class) {
                    found = methods[i];
                    break;
                }
            }
            if (found == null) {
                return "";
            }
            Object raw;
            int count = found.getParameterTypes().length;
            if (count == 1) {
                raw = found.invoke(atm, Integer.valueOf(1));
            } else if (count == 2) {
                raw = found.invoke(atm, Integer.valueOf(1), Boolean.FALSE);
            } else {
                raw = found.invoke(atm, Integer.valueOf(1), Boolean.FALSE, Boolean.FALSE);
            }
            if (!(raw instanceof List) || ((List<?>) raw).isEmpty()) {
                return "";
            }
            return pkgOf(((List<?>) raw).get(0));
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String pkgOf(Object task) {
        if (task == null) {
            return "";
        }
        String[] fields = {"topActivity", "baseActivity", "realActivity", "origActivity"};
        Class<?> type = task.getClass();
        while (type != null && type != Object.class) {
            for (int i = 0; i < fields.length; i++) {
                try {
                    java.lang.reflect.Field field = type.getDeclaredField(fields[i]);
                    field.setAccessible(true);
                    Object value = field.get(task);
                    if (value instanceof android.content.ComponentName) {
                        String pkg = ((android.content.ComponentName) value).getPackageName();
                        if (pkg != null && pkg.length() > 0) {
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

    /** Пользовательский VPN. Системный туннель (zapret и подобные, uid < 10000) не считается. */
    private static boolean vpnOn(Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return false;
            }
            Network[] nets = cm.getAllNetworks();
            if (nets == null) {
                return false;
            }
            for (int i = 0; i < nets.length; i++) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(nets[i]);
                if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    continue;
                }
                if (systemOwned(caps)) {
                    continue;
                }
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean systemOwned(NetworkCapabilities caps) {
        try {
            Object uid = caps.getClass().getMethod("getOwnerUid").invoke(caps);
            if (uid instanceof Integer) {
                int owner = ((Integer) uid).intValue();
                return owner >= 0 && owner < 10000;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
