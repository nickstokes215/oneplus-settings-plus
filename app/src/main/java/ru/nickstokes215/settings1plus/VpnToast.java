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
        hearHttps(ctx);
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
                        follow(host, back);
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
            failStreak = 0;
            usedFallback = false;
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

    private static int failStreak;
    private static boolean usedFallback;
    private static volatile String httpsLine = "";

    /** Ждёт туннель, три проверки, потом запасной клиент и ещё три. Дальше спрашивает. */
    private static void follow(Context host, String back) {
        int settle = seconds("vpn_settle", 5, 0, 15);
        int window = seconds("vpn_ping_sec", 5, 1, 10);
        String hosts = LiveFlag.get("vpn_ping", "").trim();
        boolean pingOn = "1".equals(LiveFlag.get("vpn_ping_on", "0"));
        boolean live = !"0".equals(LiveFlag.get("vpn_ping_live", "1"));
        if (!pingOn || hosts.length() == 0) {
            say(host, settle > 0 ? "VPN включён. Жду " + settle + " с." : "VPN включён.");
            sleep(settle * 1000);
            say(host, "Открываю «" + label(host, back) + "».");
            openBack(host, back);
            return;
        }
        String current = client();
        for (int round = 0; round < 2; round++) {
            for (int attempt = 1; attempt <= 3; attempt++) {
                if (!back.equals(waiting)) {
                    phase = IDLE;
                    return;
                }
                if (attempt == 1 && round == 0) {
                    say(host, settle > 0 ? "VPN включён. Жду " + settle + " с." : "VPN включён.");
                    sleep(settle * 1000);
                }
                if (!vpnOn(host)) {
                    say(host, "Жду включение VPN.");
                    if (!waitVpn(host, 40, live)) {
                        say(host, "VPN так и не включился.");
                        break;
                    }
                    sleep(1000);
                }
                String bad = pingFail(host, window, live, attempt);
                if (bad.length() == 0) {
                    say(host, "«" + firstHost(hosts) + "» ответил. Открываю «" + label(host, back) + "».");
                    XposedBridge.log("SettingsPlus: https отвечает " + firstHost(hosts));
                    openBack(host, back);
                    return;
                }
                XposedBridge.log("SettingsPlus: https молчит " + bad + " попытка " + attempt + " круг " + round);
                say(host, "«" + bad + "» молчит. Попытка " + attempt + " из 3.");
                if (attempt < 3) {
                    say(host, "Смени страну в VPN.");
                    waitNext(host, Math.max(settle, 3), live);
                }
            }
            if (round == 1) {
                break;
            }
            String next = fallbackClient(current);
            if (next.length() == 0 || next.equals(current)) {
                break;
            }
            say(host, "Три провала подряд. Закрываю «" + label(host, current)
                    + "» и открываю «" + label(host, next) + "».");
            mask(host, current, next, "");
            usedFallback = true;
            current = next;
            say(host, "Подключи запасной VPN. Жду туннель.");
            waitVpn(host, 45, live);
            sleep(Math.max(settle, 3) * 1000);
        }
        say(host, "И запасной VPN не достучался. Выбери, что делать.");
        String pick = KillBack.offer(host, "Адрес не ответил трижды и в запасном VPN. «"
                + label(host, back) + "» скорее всего не заработает.");
        if ("open".equals(pick)) {
            say(host, "Открываю «" + label(host, back) + "». Скорее всего работать не будет.");
            openBack(host, back);
            return;
        }
        say(host, "Оставил закрытым. Попробуешь позже.");
        waiting = "";
        phase = IDLE;
        failStreak = 0;
        usedFallback = false;
    }

    private static void openBack(Context host, String back) {
        if (back != null && back.length() > 0 && back.equals(waiting)) {
            mask(host, "", back, "");
        }
        waiting = "";
        phase = IDLE;
        failStreak = 0;
        usedFallback = false;
    }

    private static String fallbackClient(String current) {
        String raw = LiveFlag.get("vpn_client_alt", "").trim();
        int cut = raw.indexOf('\n');
        if (cut > 0) {
            raw = raw.substring(0, cut);
        }
        cut = raw.indexOf(',');
        if (cut > 0) {
            raw = raw.substring(0, cut);
        }
        raw = raw.trim();
        if (raw.length() > 0 && !raw.equals(current)) {
            return raw;
        }
        String happ = "su.happ.proxyutility";
        String ad = "com.adguard.vpn";
        if (happ.equals(current)) {
            return ad;
        }
        if (ad.equals(current)) {
            return happ;
        }
        return ad;
    }

    private static boolean waitVpn(Context ctx, int sec, boolean live) {
        long until = SystemClock.uptimeMillis() + sec * 1000L;
        int told = -1;
        while (SystemClock.uptimeMillis() < until) {
            if (vpnOn(ctx)) {
                return true;
            }
            int left = (int) ((until - SystemClock.uptimeMillis()) / 1000L);
            if (live && left != told && left % 2 == 0) {
                told = left;
                say(ctx, "Жду туннель… " + left + " с");
            }
            sleep(500);
        }
        return vpnOn(ctx);
    }

    private static void waitNext(Context ctx, int sec, boolean live) {
        long until = SystemClock.uptimeMillis() + sec * 1000L;
        boolean dropped = false;
        int told = -1;
        while (SystemClock.uptimeMillis() < until) {
            if (!vpnOn(ctx)) {
                dropped = true;
            }
            if (dropped && vpnOn(ctx)) {
                if (live) {
                    say(ctx, "Туннель снова поднялся. Проверяю.");
                }
                sleep(800);
                return;
            }
            int left = (int) ((until - SystemClock.uptimeMillis()) / 1000L);
            if (live && left != told && left >= 0 && left % 2 == 0) {
                told = left;
                say(ctx, dropped ? "Жду туннель… " + left + " с" : "Смени страну. Проверка через " + left + " с");
            }
            sleep(500);
        }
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

    /** Пустая строка, если HTTPS из приложения модуля получил любой код. Иначе первый молчащий. */
    private static String pingFail(Context ctx, int windowSec, boolean live, int attempt) {
        String raw = LiveFlag.get("vpn_ping", "").trim();
        if (raw.length() == 0) {
            return "";
        }
        String name = firstHost(raw);
        if (live) {
            say(ctx, "Проверяю «" + name + "», попытка " + attempt + " из 3.");
        }
        if (ctx != null) {
            try {
                if ("ru.nickstokes215.settings1plus".equals(ctx.getPackageName())) {
                    return HttpsProbe.firstSilent(ctx, raw, windowSec * 1000);
                }
            } catch (Throwable ignored) {
            }
        }
        httpsReady = false;
        httpsBad = null;
        httpsLine = "";
        try {
            Intent ask = new Intent(HttpsProbe.ASK);
            ask.setPackage("ru.nickstokes215.settings1plus");
            ask.putExtra("hosts", raw);
            ask.putExtra("timeout", windowSec * 1000);
            if (ctx != null) {
                ctx.sendBroadcast(ask);
            }
        } catch (Throwable ignored) {
        }
        long began = SystemClock.uptimeMillis();
        long until = began + (windowSec + 4L) * 1000L;
        int told = 0;
        synchronized (HTTPS) {
            while (!httpsReady && SystemClock.uptimeMillis() < until) {
                if (live) {
                    int sec = (int) ((SystemClock.uptimeMillis() - began) / 1000L);
                    if (sec >= 1 && sec != told) {
                        told = sec;
                        say(ctx, "Жду «" + name + "»… " + sec + " с");
                    }
                }
                try {
                    HTTPS.wait(400L);
                } catch (InterruptedException ignored) {
                    break;
                }
            }
        }
        if (!httpsReady) {
            return name;
        }
        if (live && httpsLine != null && httpsLine.length() > 0) {
            String one = httpsLine;
            int nl = one.indexOf('\n');
            if (nl > 0) {
                String[] lines = one.split("\n");
                for (int i = 0; i < lines.length; i++) {
                    if (lines[i].contains(name) || lines[i].contains("МОЛЧИТ") || lines[i].contains("HTTP")) {
                        one = lines[i].trim();
                        break;
                    }
                }
            }
            if (one.length() > 90) {
                one = one.substring(0, 90);
            }
            say(ctx, one);
        }
        return httpsBad == null ? "" : httpsBad;
    }

    private static volatile boolean httpsReady;
    private static volatile String httpsBad;
    private static final Object HTTPS = new Object();
    private static boolean httpsHeard;

    private static void hearHttps(Context ctx) {
        if (httpsHeard || ctx == null) {
            return;
        }
        httpsHeard = true;
        try {
            android.content.IntentFilter filter = new android.content.IntentFilter(HttpsProbe.ANSWER);
            ctx.registerReceiver(new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) {
                        return;
                    }
                    httpsBad = intent.getStringExtra("bad");
                    if (httpsBad == null) {
                        httpsBad = "";
                    }
                    String line = intent.getStringExtra("line");
                    httpsLine = line == null ? "" : line;
                    httpsReady = true;
                    synchronized (HTTPS) {
                        HTTPS.notifyAll();
                    }
                }
            }, filter, Context.RECEIVER_EXPORTED);
        } catch (Throwable t) {
            httpsHeard = false;
        }
    }

    /** Кнопка в модуле. HTTPS HEAD из этого процесса, не ICMP и не root. */
    public static String report(Context ctx, String hosts) {
        return HttpsProbe.report(ctx, hosts);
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
