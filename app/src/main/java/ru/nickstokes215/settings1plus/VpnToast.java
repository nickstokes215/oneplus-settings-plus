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
    private static final int IDLE = 0;
    private static final int CLOSING = 1;
    private static final int AT_CLIENT = 2;
    private static final int CHECKING = 3;
    private static int phase = IDLE;
    private static boolean pingDone;
    private static volatile boolean gate;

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
            phase = IDLE;
            pingDone = false;
            return;
        }
        boolean mask = "1".equals(LiveFlag.get("vpn_mask", "0"));
        if (mask && phase == AT_CLIENT && !vpnOn(ctx)) {
            pingDone = false;
        }
        if (mask && phase == AT_CLIENT && vpnOn(ctx) && !pingDone && !gate) {
            gate = true;
            pingDone = true;
            phase = CHECKING;
            final String back = waiting;
            final Context host = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        int settle = seconds("vpn_settle", 5, 0, 15);
                        int window = seconds("vpn_ping_sec", 5, 1, 10);
                        String hosts = LiveFlag.get("vpn_ping", "").trim();
                        boolean pingOn = "1".equals(LiveFlag.get("vpn_ping_on", "0"));
                        say(host, settle > 0
                                ? "VPN включён. Жду " + settle + " с."
                                : "VPN включён.");
                        sleep(settle * 1000);
                        boolean ok = true;
                        if (pingOn && hosts.length() > 0) {
                            say(host, "Проверяю " + firstHost(hosts) + ", до " + window + " с.");
                            String bad = pingFail(window);
                            ok = bad.length() == 0;
                            if (!ok) {
                                say(host, "«" + bad + "» не отвечает. Выбери другую страну в VPN.");
                                de.robv.android.xposed.XposedBridge.log("SettingsPlus: пинг молчит " + bad);
                                phase = AT_CLIENT;
                                return;
                            }
                            say(host, "«" + firstHost(hosts) + "» отвечает. Открываю «" + label(host, back) + "».");
                            de.robv.android.xposed.XposedBridge.log("SettingsPlus: пинг отвечает " + firstHost(hosts));
                        } else {
                            say(host, "Открываю «" + label(host, back) + "».");
                        }
                        if (ok) {
                            mask(host, "", back, "");
                            waiting = "";
                            phase = IDLE;
                        }
                    } finally {
                        gate = false;
                    }
                }
            }, "s1p-vpn-back").start();
            return;
        }
        if (mask && (phase == CLOSING || phase == CHECKING || gate)) {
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
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (mask) {
            if (pkg.equals(client())) {
                return;
            }
            if (phase == AT_CLIENT && now - lastAt < 8000L) {
                return;
            }
            waiting = pkg;
            lastAt = now;
            phase = CLOSING;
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

    private static int seconds(String key, int fallback, int min, int max) {
        try {
            int sec = Integer.parseInt(LiveFlag.get(key, String.valueOf(fallback)));
            if (sec < min) {
                return min;
            }
            if (sec > max) {
                return max;
            }
            return sec;
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static void sleep(int ms) {
        if (ms <= 0) {
            return;
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    /** Пустая строка, если все адреса ответили. Иначе первый молчащий. */
    private static String pingFail(int windowSec) {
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
            if (i > 0) {
                sleep(seconds("vpn_ping_gap", 1, 0, 5) * 1000);
            }
            if (!ping(host, windowSec)) {
                return host;
            }
        }
        return "";
    }

    private static boolean ping(String host, int windowSec) {
        int wait = windowSec < 1 ? 1 : windowSec;
        String face = tunnel();
        String via = face.length() == 0 ? "" : " -I " + face;
        String out = RootCmd.read("ping" + via + " -c 1 -W " + wait + " " + host
                + "\necho ICMP:$?\nexit\n", 8000, (wait + 3) * 1000);
        return out.contains("bytes from") || out.contains("1 received") || out.contains("ttl=")
                || out.contains("ICMP:0");
    }

    /** Туннель Happ и AdGuard обычно называется tun0. Пинг без него идёт мимо VPN. */
    private static String tunnel() {
        String list = RootCmd.read("ls /sys/class/net\nexit\n", 2000, 2500);
        String[] parts = list.split("\\s+");
        for (int i = 0; i < parts.length; i++) {
            String name = parts[i].trim();
            if (name.startsWith("tun") || name.startsWith("wg") || name.startsWith("ppp")) {
                return name;
            }
        }
        return "";
    }

    /** Кнопка в модуле. Пишет сырой ответ, чтобы было видно, идёт ли пакет через туннель. */
    public static String report(String hosts) {
        String raw = hosts == null ? "" : hosts.trim();
        if (raw.length() == 0) {
            return "Список адресов пуст.";
        }
        String face = tunnel();
        StringBuilder out = new StringBuilder();
        out.append(face.length() == 0
                ? "Интерфейс VPN не найден. Проверка идёт напрямую, не через туннель.\n"
                : "Интерфейс VPN: " + face + "\n");
        String[] parts = raw.split("[,;\\s]+");
        int seen = 0;
        for (int i = 0; i < parts.length; i++) {
            String host = parts[i].trim();
            if (!host.matches("[A-Za-z0-9._-]{1,80}")) {
                continue;
            }
            if (seen > 0) {
                sleep(seconds("vpn_ping_gap", 1, 0, 5) * 1000);
            }
            seen++;
            String via = face.length() == 0 ? "" : " -I " + face;
            String ans = RootCmd.read("ping" + via + " -c 1 -W 5 " + host + "\necho ICMP:$?\nexit\n",
                    8000, 9000);
            boolean ok = ans.contains("bytes from") || ans.contains("1 received")
                    || ans.contains("ttl=") || ans.contains("ICMP:0");
            out.append(host).append(ok ? ": отвечает" : ": молчит").append('\n');
            String flat = ans.replace('\n', ' ').trim();
            if (flat.length() > 220) {
                flat = flat.substring(0, 220);
            }
            out.append(flat).append('\n');
        }
        if (seen == 0) {
            return "В списке нет адреса. Пиши домен, например grok.com.";
        }
        return out.toString();
    }

    private static void mask(Context ctx, String kill, String open, String cmd) {
        if (ctx == null) {
            return;
        }
        try {
            Intent intent = new Intent(VpnMask.ACTION);
            intent.setPackage("ru.nickstokes215.settings1plus");
            intent.putExtra("kill", kill == null ? "" : kill);
            intent.putExtra("open", open == null ? "" : open);
            intent.putExtra("cmd", cmd == null ? "" : cmd);
            intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            ctx.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
    }

    private static String autoCmd() {
        if (!"1".equals(LiveFlag.get("vpn_auto", "0"))) {
            return "";
        }
        String raw = LiveFlag.get("vpn_auto_cmd", "").trim();
        if (raw.length() == 0 || raw.length() > 180 || raw.indexOf('\n') >= 0) {
            return "";
        }
        if (raw.indexOf(';') >= 0 || raw.indexOf('|') >= 0 || raw.indexOf('&') >= 0
                || raw.indexOf('`') >= 0 || raw.indexOf('$') >= 0) {
            return "";
        }
        return raw;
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
                try {
                    if (stop.length() > 0 && copyThis(stop)) {
                        say(host, "Копирую строку…");
                        String typed = InputGrab.pull(host);
                        if (typed.length() > 0) {
                            InputGrab.copy(host, typed);
                            say(host, "Строка скопирована.");
                        } else {
                            say(host, "Строку скопировать не удалось.");
                        }
                    }
                    boolean auto = autoCmd().length() > 0;
                    if (stop.length() > 0) {
                        say(host, auto
                                ? "Закрываю «" + label(host, stop) + "». Открываю «" + label(host, start) + "» и подключаю."
                                : "Закрываю «" + label(host, stop) + "». Открываю «" + label(host, start) + "». Выбери страну.");
                    }
                    mask(host, stop, start, stop.length() > 0 ? autoCmd() : "");
                } finally {
                    if (stop.length() > 0) {
                        phase = AT_CLIENT;
                    }
                }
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
