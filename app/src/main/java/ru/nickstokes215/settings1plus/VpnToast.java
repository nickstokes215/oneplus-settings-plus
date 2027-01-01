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
            Tr.t("Без VPN это приложение не заработает. Включи VPN и открой его снова.");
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
        Tr.attach(ctx);
        if (ctx == null) {
            return;
        }
        hearHttps(ctx);
        hearGemini(ctx);
        hearYoutube(ctx);
        hearSpeed(ctx);
        String seen = alias(front(ctx));
        if (telegram(ctx, seen)) {
            return;
        }
        String raw = LiveFlag.get("vpn_pkgs", "");
        boolean ytWatch = ytWanted(seen);
        boolean grokWatch = grokWanted(seen);
        if (raw.trim().length() == 0 && !ytWatch && !grokWatch) {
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
        String pkg = seen;
        if (pkg.length() == 0 || (!listed(raw, pkg) && !ytWatch && !grokWatch) || !safe(pkg)) {
            if (!pkg.equals(lastPkg)) {
                lastPkg = pkg;
            }
            return;
        }
        lastPkg = pkg;
        if (vpnOn(ctx)) {
            if (!upWanted()) {
                return;
            }
            long nowUp = SystemClock.uptimeMillis();
            if (gate || pkg.equals(upPkg) && nowUp - upAt < 45000L) {
                return;
            }
            upPkg = pkg;
            upAt = nowUp;
            gate = true;
            final String backUp = pkg;
            final Context hostUp = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        checkWhileUp(hostUp, backUp);
                    } finally {
                        gate = false;
                    }
                }
            }, "s1p-vpn-up").start();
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

    private static long upAt;
    private static String upPkg = "";

    /** 0 — не трогать уже поднятый VPN. toast — короткие надписи. act — ещё и действие, если пинг молчит. */
    private static boolean upWanted() {
        String mode = LiveFlag.get("vpn_up_mode", "0");
        return "toast".equals(mode) || "act".equals(mode);
    }

    /**
     * VPN уже есть. Сначала короткая проверка, потом пинг, потом скорость, если пинг прошёл.
     * Если пинг молчит: тост, закрытие как без VPN или перезапуск клиента через root.
     */
    private static void checkWhileUp(Context host, String back) {
        Tr.attach(host);
        String mode = LiveFlag.get("vpn_up_mode", "0");
        say(host, Tr.t("VPN уже включён. Проверка."));
        String who = profile(back);
        int window = seconds("vpn_ping_sec", 5, 1, 10);
        say(host, Tr.t("Пинг."));
        String bad = pingFail(host, window, false, 1, 1, who);
        if (bad.length() == 0) {
            if ("1".equals(LiveFlag.get("vpn_speed_on", "0"))) {
                say(host, Tr.t("Скорость."));
                String speed = speedLine(host);
                say(host, speed.length() > 0 ? speed : Tr.t("Скорость не замерилась."));
            }
            say(host, Tr.t("VPN живой."));
            return;
        }
        say(host, Tr.t("Пинг не прошёл. Смени страну или переподключи VPN."));
        if (!"act".equals(mode)) {
            return;
        }
        String fail = LiveFlag.get("vpn_up_fail", "toast");
        if ("restart".equals(fail)) {
            say(host, Tr.t("Перезапускаю клиент VPN через root."));
            if (restartClient(host)) {
                say(host, Tr.t("Клиент VPN перезапущен. Подожди туннель."));
                return;
            }
            say(host, Tr.t("Перезапуск через root не вышел."));
        }
        if ("close".equals(fail)) {
            say(host, Tr.t("Закрываю приложение и открываю VPN, как будто туннеля нет."));
            waiting = back;
            phase = CLOSING;
            ask(host, back, client());
            return;
        }
        say(host, Tr.t("Приложение не закрываю."));
    }

    /** force-stop клиента и повторный запуск. Пакет берётся из поля клиента, без чужих символов. */
    private static boolean restartClient(Context ctx) {
        String pkg = client();
        if (pkg.length() == 0 || pkg.indexOf(' ') >= 0 || pkg.indexOf(';') >= 0
                || pkg.indexOf('|') >= 0 || pkg.indexOf('&') >= 0 || pkg.indexOf('/') >= 0) {
            return false;
        }
        String script = "am force-stop " + pkg + "\nsleep 1\n"
                + "monkey -p " + pkg + " -c android.intent.category.LAUNCHER 1\nexit 0\n";
        try {
            String out = RootCmd.read(script, 8000, 6000);
            return out != null && out.length() > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    private static int failStreak;
    private static boolean usedFallback;
    private static volatile String httpsLine = "";

    /** Ждёт туннель, три проверки, потом запасной клиент и ещё три. Дальше спрашивает. */
    private static void follow(Context host, String back) {
        Tr.attach(host);
        int settle = seconds("vpn_settle", 5, 0, 15);
        int window = seconds("vpn_ping_sec", 5, 1, 10);
        String hosts = LiveFlag.get("vpn_ping", "").trim();
        boolean pingOn = "1".equals(LiveFlag.get("vpn_ping_on", "0"));
        boolean live = !"0".equals(LiveFlag.get("vpn_ping_live", "1"));
        String whoEarly = profile(back);
        boolean named = "gemini".equals(whoEarly) || "youtube".equals(whoEarly) || "grok".equals(whoEarly);
        if ("skip".equals(whoEarly) || !pingOn || (hosts.length() == 0 && !named)) {
            say(host, settle > 0 ? Tr.t("VPN включён. Жду ") + settle + Tr.t(" с.") : Tr.t("VPN включён."));
            sleep(settle * 1000);
            say(host, Tr.t("Открываю «") + label(host, back) + "».");
            openBack(host, back);
            return;
        }
        String current = client();
        int tries = seconds("vpn_tries", 3, 1, 30);
        String who = profile(back);
        for (int round = 0; round < 2; round++) {
            for (int attempt = 1; attempt <= tries; attempt++) {
                if (!back.equals(waiting)) {
                    phase = IDLE;
                    return;
                }
                if (attempt == 1 && round == 0) {
                    say(host, settle > 0 ? Tr.t("VPN включён. Жду ") + settle + Tr.t(" с.") : Tr.t("VPN включён."));
                    sleep(settle * 1000);
                }
                if (!vpnOn(host)) {
                    say(host, Tr.t("Жду включение VPN."));
                    if (!waitVpn(host, 40, live)) {
                        say(host, Tr.t("VPN так и не включился."));
                        break;
                    }
                    sleep(1000);
                }
                String bad = pingFail(host, window, live, attempt, tries, who);
                if (bad.length() == 0) {
                    if ("1".equals(LiveFlag.get("vpn_speed_on", "0"))) {
                        say(host, Tr.t("Замеряю скорость…"));
                        String speed = speedLine(host);
                        if (speed.length() > 0) {
                            say(host, speed);
                        } else {
                            say(host, Tr.t("Скорость не замерилась."));
                        }
                    }
                    say(host, Tr.t("Проверка прошла. Открываю «") + label(host, back) + "».");
                    XposedBridge.log("SettingsPlus: проверка ок " + who + " " + back);
                    openBack(host, back);
                    return;
                }
                XposedBridge.log("SettingsPlus: проверка молчит " + bad + " попытка " + attempt + " из " + tries);
                say(host, clipLine(bad) + Tr.t(" Попытка ") + attempt + Tr.t(" из ") + tries + ".");
                if (attempt < tries) {
                    say(host, Tr.t("Смени страну в VPN."));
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
            say(host, tries + Tr.t(" провалов подряд. Закрываю «") + label(host, current)
                    + Tr.t("» и открываю «") + label(host, next) + "».");
            mask(host, current, next, "");
            usedFallback = true;
            current = next;
            say(host, "Подключи запасной VPN. Жду туннель.");
            waitVpn(host, 45, live);
            sleep(Math.max(settle, 3) * 1000);
        }
        say(host, Tr.t("И запасной VPN не достучался. Выбери, что делать."));
        String pick = KillBack.offer(host, advice(host, back, tries));
        if ("open".equals(pick)) {
            say(host, Tr.t("Открываю «") + label(host, back) + Tr.t("». Скорее всего работать не будет."));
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
        Tr.attach(host);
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
        Tr.attach(ctx);
        long until = SystemClock.uptimeMillis() + sec * 1000L;
        int told = -1;
        while (SystemClock.uptimeMillis() < until) {
            if (vpnOn(ctx)) {
                return true;
            }
            int left = (int) ((until - SystemClock.uptimeMillis()) / 1000L);
            if (live && left != told && left % 2 == 0) {
                told = left;
                say(ctx, Tr.t("Жду туннель… ") + left + Tr.t(" с"));
            }
            sleep(500);
        }
        return vpnOn(ctx);
    }

    private static void waitNext(Context ctx, int sec, boolean live) {
        Tr.attach(ctx);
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
                say(ctx, dropped ? Tr.t("Жду туннель… ") + left + Tr.t(" с") : Tr.t("Смени страну. Проверка через ") + left + Tr.t(" с"));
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

    /** Пустая строка — можно открывать. Иначе текст, почему проверка не прошла. */
    private static String pingFail(Context ctx, int windowSec, boolean live, int attempt, int tries, String who) {
        Tr.attach(ctx);
        if ("gemini".equals(who)) {
            return geminiFail(ctx, windowSec, live, attempt, tries);
        }
        if ("youtube".equals(who)) {
            return youtubeFail(ctx, live, attempt, tries);
        }
        if ("skip".equals(who)) {
            return "";
        }
        String raw = hostsFor(who);
        if (raw.length() == 0) {
            return "";
        }
        String name = firstHost(raw);
        if (live) {
            say(ctx, Tr.t("Проверяю «") + name + Tr.t("», попытка ") + attempt + Tr.t(" из ") + tries + ".");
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
                        say(ctx, Tr.t("Жду «") + name + "»… " + sec + Tr.t(" с"));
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
            return name.length() == 0 ? Tr.t("адрес") : name;
        }
        if (live && httpsLine != null && httpsLine.length() > 0) {
            say(ctx, clipLine(httpsLine));
        }
        return httpsBad == null ? "" : httpsBad;
    }

    private static String geminiFail(Context ctx, int windowSec, boolean live, int attempt, int tries) {
        Tr.attach(ctx);
        if (live) {
            say(ctx, Tr.t("Gemini: страна по версии Google, попытка ") + attempt + Tr.t(" из ") + tries + ".");
        }
        if (ctx != null) {
            try {
                if ("ru.nickstokes215.settings1plus".equals(ctx.getPackageName())) {
                    String line = GeminiProbe.report(ctx);
                    if (line.startsWith("OK")) {
                        if (live) {
                            say(ctx, line);
                        }
                        return "";
                    }
                    return line;
                }
            } catch (Throwable ignored) {
            }
        }
        geminiReady = false;
        geminiLine = "";
        try {
            Intent ask = new Intent(GeminiProbe.ASK);
            ask.setPackage("ru.nickstokes215.settings1plus");
            ask.putExtra("timeout", Math.max(8000, windowSec * 1000));
            ask.putExtra("allow", LiveFlag.get("vpn_gemini_allow", ""));
            ask.putExtra("fresh", 1);
            if (ctx != null) {
                ctx.sendBroadcast(ask);
            }
        } catch (Throwable ignored) {
        }
        long until = SystemClock.uptimeMillis() + 48000L;
        synchronized (GEMINI) {
            while (!geminiReady && SystemClock.uptimeMillis() < until) {
                try {
                    GEMINI.wait(400L);
                } catch (InterruptedException ignored) {
                    break;
                }
            }
        }
        if (!geminiReady) {
            return Tr.t("Gemini не ответил");
        }
        String line = geminiLine == null ? "" : geminiLine;
        if (live && line.length() > 0) {
            say(ctx, clipLine(line));
        }
        return line.startsWith("OK") ? "" : (line.length() == 0 ? Tr.t("Gemini молчит") : line);
    }

    private static String youtubeFail(Context ctx, boolean live, int attempt, int tries) {
        Tr.attach(ctx);
        if (live) {
            say(ctx, Tr.t("YouTube: сайт, видео-CDN и скорость, попытка ") + attempt + Tr.t(" из ") + tries + ".");
        }
        if (ctx != null) {
            try {
                if ("ru.nickstokes215.settings1plus".equals(ctx.getPackageName())) {
                    String line = YouTubeProbe.report(ctx);
                    String head = firstLine(line);
                    if (head.startsWith("OK")) {
                        if (live) {
                            say(ctx, head);
                        }
                        return "";
                    }
                    return head.length() == 0 ? Tr.t("YouTube молчит") : head;
                }
            } catch (Throwable ignored) {
            }
        }
        youtubeReady = false;
        youtubeLine = "";
        try {
            Intent ask = new Intent(YouTubeProbe.ASK);
            ask.setPackage("ru.nickstokes215.settings1plus");
            if (ctx != null) {
                ctx.sendBroadcast(ask);
            }
        } catch (Throwable ignored) {
        }
        long until = SystemClock.uptimeMillis() + 45000L;
        synchronized (YOUTUBE) {
            while (!youtubeReady && SystemClock.uptimeMillis() < until) {
                try {
                    YOUTUBE.wait(400L);
                } catch (InterruptedException ignored) {
                    break;
                }
            }
        }
        if (!youtubeReady) {
            return Tr.t("YouTube не ответил");
        }
        String line = firstLine(youtubeLine);
        if (live && line.length() > 0) {
            say(ctx, clipLine(line));
        }
        return line.startsWith("OK") ? "" : (line.length() == 0 ? Tr.t("YouTube молчит") : line);
    }

    private static String speedLine(Context ctx) {
        Tr.attach(ctx);
        if (ctx != null) {
            try {
                if ("ru.nickstokes215.settings1plus".equals(ctx.getPackageName())) {
                    return SpeedProbe.measure();
                }
            } catch (Throwable ignored) {
            }
        }
        speedReady = false;
        speedLine = "";
        try {
            Intent ask = new Intent(SpeedProbe.ASK);
            ask.setPackage("ru.nickstokes215.settings1plus");
            if (ctx != null) {
                ctx.sendBroadcast(ask);
            }
        } catch (Throwable ignored) {
        }
        long until = SystemClock.uptimeMillis() + 20000L;
        synchronized (SPEED) {
            while (!speedReady && SystemClock.uptimeMillis() < until) {
                try {
                    SPEED.wait(400L);
                } catch (InterruptedException ignored) {
                    break;
                }
            }
        }
        return speedLine == null ? "" : speedLine;
    }

    private static volatile boolean youtubeReady;
    private static volatile String youtubeLine = "";
    private static final Object YOUTUBE = new Object();
    private static boolean youtubeHeard;
    private static volatile boolean speedReady;
    private static volatile String speedLine = "";
    private static final Object SPEED = new Object();
    private static boolean speedHeard;
    private static long tgAt;

    private static volatile boolean geminiReady;
    private static volatile String geminiLine = "";
    private static final Object GEMINI = new Object();
    private static boolean geminiHeard;

    private static void hearGemini(Context ctx) {
        Tr.attach(ctx);
        if (geminiHeard || ctx == null) {
            return;
        }
        geminiHeard = true;
        try {
            android.content.IntentFilter filter = new android.content.IntentFilter(GeminiProbe.ANSWER);
            ctx.registerReceiver(new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) {
                        return;
                    }
                    geminiLine = intent.getStringExtra("line");
                    if (geminiLine == null) {
                        geminiLine = "";
                    }
                    geminiReady = true;
                    synchronized (GEMINI) {
                        GEMINI.notifyAll();
                    }
                }
            }, filter, Context.RECEIVER_EXPORTED);
        } catch (Throwable t) {
            geminiHeard = false;
        }
    }

    /** grok — короткий HTTPS. gemini и youtube — свои проверки. skip — просто открыть заново. */
    private static String profile(String pkg) {
        if (pkg == null) {
            return "plain";
        }
        if (pkg.contains("apps.bard") || "com.google.android.googlequicksearchbox".equals(pkg)) {
            return checkOn("vpn_check_gemini") ? "gemini" : "skip";
        }
        if (ytClient(pkg)) {
            return checkOn("vpn_check_yt") ? "youtube" : "skip";
        }
        if (pkg.contains("grok")) {
            return checkOn("vpn_check_grok") ? "grok" : "skip";
        }
        return "plain";
    }

    /** Выключенный тумблер проверки — «0». Пустого ключа ещё нет, поэтому проверка включена. */
    private static boolean checkOn(String key) {
        return !"0".equals(LiveFlag.get(key, "1"));
    }

    /**
     * Экран Gemini часто принадлежит приложению Google, а в списке записан bard.
     * «Обведи и найди» — тоже Google, но это не Gemini: omnient и circle search не маскируем.
     */
    private static String alias(String token) {
        if (circleSearch(token)) {
            return "";
        }
        String pkg = frontPkg(token);
        if ("com.google.android.googlequicksearchbox".equals(pkg)
                && listed(LiveFlag.get("vpn_pkgs", ""), "com.google.android.apps.bard")) {
            return "com.google.android.apps.bard";
        }
        return pkg;
    }

    /** Пакет из «пакет» или «пакет/класс». */
    private static String frontPkg(String token) {
        if (token == null) {
            return "";
        }
        int cut = token.indexOf('/');
        String pkg = cut < 0 ? token : token.substring(0, cut);
        return pkg == null ? "" : pkg;
    }

    /** Обведи и найди, Lens и контекстный поиск. Запуск Gemini сюда не попадает. */
    private static boolean circleSearch(String token) {
        if (token == null || token.length() == 0) {
            return false;
        }
        String low = token.toLowerCase(java.util.Locale.ROOT);
        return low.contains("omnient")
                || low.contains("circlesearch")
                || low.contains("circle_to_search")
                || low.contains("circletosearch")
                || low.contains("contextualsearch")
                || low.contains("lensactivity")
                || low.contains(".lens.")
                || low.contains("lenslauncher")
                || low.contains("visualsearch")
                || low.contains("screencircle")
                || low.contains("colordirect")
                || low.contains("directui")
                || low.contains("imagesearch")
                || low.contains("googlelens");
    }

    /** true — это тост Telegram, маскировку не запускать. Приложение не закрывается. */
    private static boolean telegram(Context ctx, String pkg) {
        Tr.attach(ctx);
        if (!"1".equals(LiveFlag.get("vpn_tg_on", "0")) || pkg == null || pkg.length() == 0) {
            return false;
        }
        String raw = LiveFlag.get("vpn_tg_pkgs", "").trim();
        if (raw.length() == 0) {
            raw = "ir.p2021.telegraph";
        }
        if (!listed(raw, pkg)) {
            return false;
        }
        if (vpnOn(ctx)) {
            return false;
        }
        long now = SystemClock.uptimeMillis();
        if (now - tgAt < 8000L) {
            return true;
        }
        tgAt = now;
        String text = LiveFlag.get("vpn_tg_text", "").trim();
        if (text.length() == 0) {
            text = Tr.t("Telegram в России не ходит напрямую. Нужен VPN, прокси или tgwsproxy.");
        }
        int size = 15;
        try {
            size = Integer.parseInt(LiveFlag.get("vpn_tg_size", "15").trim());
        } catch (Throwable ignored) {
        }
        boolean italic = "1".equals(LiveFlag.get("vpn_tg_italic", "0"));
        int color = 0;
        try {
            String hex = LiveFlag.get("vpn_tg_color", "").trim();
            if (hex.length() > 0) {
                color = (int) Long.parseLong(hex, 16);
            }
        } catch (Throwable ignored) {
        }
        String look = LiveFlag.get("vpn_tg_look", "");
        KillBack.sayOwn(ctx, text, size, italic, color, look);
        return true;
    }

    /** Клиент YouTube закрывается так же, как Grok, даже если его нет в общем списке. */
    private static boolean ytWanted(String pkg) {
        return "1".equals(LiveFlag.get("vpn_yt_on", "1")) && ytClient(pkg);
    }

    /** Любой пакет со словом grok и дописанные клоны. Тумблер лежит в самом блоке Grok. */
    private static boolean grokWanted(String pkg) {
        return "1".equals(LiveFlag.get("vpn_grok_on", "1")) && grokClient(pkg);
    }

    private static boolean grokClient(String pkg) {
        if (pkg == null || pkg.length() == 0) {
            return false;
        }
        if (pkg.contains("grok")) {
            return true;
        }
        String raw = LiveFlag.get("vpn_grok_pkgs", "").trim();
        if (raw.length() == 0) {
            return "ai.x.grok".equals(pkg);
        }
        return listed(raw, pkg);
    }

    private static boolean ytClient(String pkg) {
        if (pkg == null || pkg.length() == 0) {
            return false;
        }
        if (pkg.contains("youtube")) {
            return true;
        }
        String raw = LiveFlag.get("vpn_yt_pkgs", "").trim();
        if (raw.length() == 0) {
            return "com.google.android.youtube".equals(pkg);
        }
        return listed(raw, pkg);
    }

    private static String firstLine(String raw) {
        if (raw == null) {
            return "";
        }
        int nl = raw.indexOf('\n');
        String line = nl < 0 ? raw : raw.substring(0, nl);
        return line.trim();
    }

    private static void hearYoutube(Context ctx) {
        Tr.attach(ctx);
        if (youtubeHeard || ctx == null) {
            return;
        }
        youtubeHeard = true;
        try {
            android.content.IntentFilter filter = new android.content.IntentFilter(YouTubeProbe.ANSWER);
            ctx.registerReceiver(new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) {
                        return;
                    }
                    youtubeLine = intent.getStringExtra("line");
                    if (youtubeLine == null) {
                        youtubeLine = "";
                    }
                    youtubeReady = true;
                    synchronized (YOUTUBE) {
                        YOUTUBE.notifyAll();
                    }
                }
            }, filter, Context.RECEIVER_EXPORTED);
        } catch (Throwable t) {
            youtubeHeard = false;
        }
    }

    private static void hearSpeed(Context ctx) {
        Tr.attach(ctx);
        if (speedHeard || ctx == null) {
            return;
        }
        speedHeard = true;
        try {
            android.content.IntentFilter filter = new android.content.IntentFilter(SpeedProbe.ANSWER);
            ctx.registerReceiver(new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) {
                        return;
                    }
                    speedLine = intent.getStringExtra("line");
                    if (speedLine == null) {
                        speedLine = "";
                    }
                    speedReady = true;
                    synchronized (SPEED) {
                        SPEED.notifyAll();
                    }
                }
            }, filter, Context.RECEIVER_EXPORTED);
        } catch (Throwable t) {
            speedHeard = false;
        }
    }

    private static String hostsFor(String who) {
        String custom = LiveFlag.get("vpn_ping", "").trim();
        if ("youtube".equals(who)) {
            return "www.youtube.com youtubei.googleapis.com";
        }
        if ("grok".equals(who)) {
            return custom.length() == 0 ? "grok.com" : custom;
        }
        return custom;
    }

    private static String advice(Context host, String back, int tries) {
        Tr.attach(host);
        String kind = profile(back);
        String head = Tr.t("Проверка не прошла ") + tries + Tr.t(" раз и в запасном VPN.\n«")
                + label(host, back) + Tr.t("» скорее всего не заработает.");
        String extra = "";
        if ("gemini".equals(kind)) {
            extra = "\nУ Gemini обычный пинг сайта врёт: Google отдаёт 200 и заглушку. Смотрелась страна, которую вписал сам Google, и мобильный бэкенд.";
        } else if ("youtube".equals(kind)) {
            extra = "\nДля YouTube смотрелись сайт, кэш googlevideo и кусок реального потока. Медленнее 180 КБ/с — это замедление, не «сайт открылся».";
        }
        return head + extra + Tr.t("\nЧто можно сделать")
                + Tr.t("\n• Сменить страну ещё раз. Для Gemini лучше США, Германия или Нидерланды.")
                + Tr.t("\n• Выключить Wi-Fi и включить снова.")
                + Tr.t("\n• Выключить мобильные данные и включить снова.")
                + Tr.t("\n• На секунду включить авиарежим и выключить.")
                + Tr.t("\n• В клиенте VPN выключить IPv6: Google часто режет подсеть по IPv6, хотя IPv4 чистый.")
                + Tr.t("\n• В раздельном туннеле добавить и само приложение, и Google (com.google.android.googlequicksearchbox).")
                + Tr.t("\n• Перезагрузить телефон и открыть заново.")
                + Tr.t("\n«Всё равно открыть» запустит приложение с предупреждением.");
    }

    private static String clipLine(String raw) {
        if (raw == null) {
            return "";
        }
        String one = raw.trim();
        int nl = one.indexOf('\n');
        if (nl > 0) {
            String[] lines = one.split("\n");
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i].trim();
                if (line.contains("HTTP") || line.contains("МОЛЧИТ") || line.startsWith("OK")
                        || line.contains("ГЕО") || line.contains("Gemini")) {
                    one = line;
                    break;
                }
            }
            if (one.indexOf('\n') > 0) {
                one = lines[0].trim();
            }
        }
        if (one.length() > 110) {
            return one.substring(0, 110);
        }
        return one;
    }

    private static volatile boolean httpsReady;
    private static volatile String httpsBad;
    private static final Object HTTPS = new Object();
    private static boolean httpsHeard;

    private static void hearHttps(Context ctx) {
        Tr.attach(ctx);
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
        Tr.attach(ctx);
        return HttpsProbe.report(ctx, hosts);
    }

    private static void mask(Context ctx, String kill, String open, String cmd) {
        Tr.attach(ctx);
        if (ctx == null) {
            return;
        }
        try {
            Intent intent = new Intent(VpnMask.ACTION);
            intent.setPackage("ru.nickstokes215.settings1plus");
            intent.putExtra("kill", kill == null ? "" : kill);
            intent.putExtra("also", alsoFor(kill));
            intent.putExtra("open", open == null ? "" : open);
            intent.putExtra("cmd", cmd == null ? "" : cmd);
            intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            ctx.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
    }

    /** Вместе с Gemini гасится приложение Google. Обратно открывается только Gemini. */
    private static String alsoFor(String kill) {
        if ("com.google.android.apps.bard".equals(kill)
                && !"0".equals(LiveFlag.get("vpn_gemini_both", "1"))) {
            return "com.google.android.googlequicksearchbox";
        }
        return "";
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
        Tr.attach(ctx);
        try {
            KillBack.say(ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx, text);
        } catch (Throwable ignored) {
        }
    }

    private static String label(Context ctx, String pkg) {
        Tr.attach(ctx);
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
        Tr.attach(ctx);
        final String stop = kill == null ? "" : kill;
        final String start = open == null ? "" : open;
        final Context host = ctx;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    if (stop.length() > 0 && copyThis(stop)) {
                        say(host, Tr.t("Копирую строку…"));
                        String typed = InputGrab.pull(host);
                        if (typed.length() > 0) {
                            InputGrab.copy(host, typed);
                            say(host, Tr.t("Строка скопирована."));
                        } else {
                            say(host, Tr.t("Строку скопировать не удалось."));
                        }
                    }
                    boolean auto = autoCmd().length() > 0;
                    if (stop.length() > 0) {
                        say(host, auto
                                ? Tr.t("Закрываю «") + label(host, stop) + Tr.t("». Открываю «") + label(host, start) + Tr.t("» и подключаю.")
                                : Tr.t("Закрываю «") + label(host, stop) + Tr.t("». Открываю «") + label(host, start) + Tr.t("». Выбери страну."));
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
        Tr.attach(ctx);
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
            android.content.ComponentName top = tasks.get(0).topActivity;
            return top.getPackageName() + "/" + top.getClassName();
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
                        android.content.ComponentName component = (android.content.ComponentName) value;
                        String pkg = component.getPackageName();
                        String cls = component.getClassName();
                        if (pkg != null && pkg.length() > 0) {
                            if (cls != null && cls.length() > 0) {
                                return pkg + "/" + cls;
                            }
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
        Tr.attach(ctx);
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
