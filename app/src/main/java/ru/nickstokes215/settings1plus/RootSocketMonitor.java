package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.content.pm.PackageManager;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Pattern;

/**
 * Внешняя проверка из режима Root.
 * Сначала канал, потом сокеты процесса в /proc/net, потом свежие ошибки logcat.
 * Поток здесь обычный фоновый: в модуле нет корутин, роль та же, что у Dispatchers.IO.
 */
public final class RootSocketMonitor {

    private static final Pattern NET_ERR = Pattern.compile(
            "UnknownHostException|SocketTimeoutException|ConnectException|SSLException|NoRouteToHost|"
                    + "UNAVAILABLE|StreamReset|ERR_CONNECTION|ERR_NETWORK|Failed to connect|Connection reset|EOFException");

    private RootSocketMonitor() {
    }

    public static final class Snapshot {
        public String status = WatchdogControl.ST_STOPPED;
        public int tcpLive;
        public int tcpStuck;
        public int quic;
        public int logHits;
        public boolean netUp;
        public boolean rootOk;
        public boolean running;
        public String action = "";
    }

    public static Snapshot check(Context ctx) {
        Snapshot snap = new Snapshot();
        String target = WatchdogControl.pkg(ctx);
        String checkUrl = WatchdogControl.url(ctx);
        snap.netUp = httpAlive(checkUrl);
        if (!snap.netUp) {
            snap.status = WatchdogControl.ST_NET;
            snap.action = "Нет ответа " + checkUrl;
            return snap;
        }
        String proc = RootCmd.read(procScript(target), 180000, 7000);
        snap.rootOk = proc.contains("WD_BEGIN");
        if (!snap.rootOk) {
            snap.status = WatchdogControl.ST_IDLE;
            snap.action = "Root не прочитал сокеты";
            return snap;
        }
        String pid = between(proc, "WD_PID_BEGIN", "WD_PID_END").trim();
        snap.running = pid.length() > 0 && pid.matches("[0-9][0-9 ]*");
        if (!snap.running) {
            snap.status = WatchdogControl.ST_STOPPED;
            snap.action = "Процесс не запущен";
            return snap;
        }
        int uid = uidOf(ctx, target);
        countSockets(between(proc, "WD_NET", "WD_NET_DONE"), uid, snap);
        String since = TargetStore.get(ctx, "watchdog_log_ts", "");
        String log = RootCmd.read(logScript(uid, since), 80000, 5000);
        snap.logHits = countErrors(log);
        String stamp = newestStamp(log);
        if (stamp.length() > 0) {
            try {
                TargetStore.prefs(ctx).edit().putString("watchdog_log_ts", stamp).commit();
            } catch (Throwable ignored) {
            }
        }
        if (snap.tcpStuck > 0 || snap.logHits > 0) {
            snap.status = WatchdogControl.ST_BROKEN;
            snap.action = "Зависло: TCP " + snap.tcpStuck + ", ошибки " + snap.logHits;
            return snap;
        }
        if (snap.tcpLive == 0 && snap.quic == 0) {
            snap.status = WatchdogControl.ST_IDLE;
            snap.action = "Процесс жив, активных сокетов нет";
            return snap;
        }
        snap.status = WatchdogControl.ST_ONLINE;
        snap.action = "Соединения живые";
        return snap;
    }

    /** Любой HTTP-код, включая 200, 301 и 403, значит, что маршрут до адреса есть. */
    static boolean httpAlive(String raw) {
        String url = WatchdogControl.safeUrl(raw);
        if (probe(url, "HEAD")) {
            return true;
        }
        return probe(url, "GET");
    }

    private static boolean probe(String url, String method) {
        HttpURLConnection link = null;
        try {
            link = (HttpURLConnection) new URL(url).openConnection();
            link.setConnectTimeout(6000);
            link.setReadTimeout(6000);
            link.setInstanceFollowRedirects(false);
            link.setRequestMethod(method);
            link.setRequestProperty("User-Agent", "Settings1Plus-Watchdog");
            int code = link.getResponseCode();
            return code > 0;
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (link != null) {
                try {
                    link.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static String procScript(String pkg) {
        // Метки не должны начинаться друг с друга: «WD_PID» находился внутри «WD_PID_DONE»,
        // и pid всегда выходил пустым. Отсюда вечное «Процесс не запущен».
        return "echo WD_BEGIN\n"
                + "echo WD_PID_BEGIN\n"
                + "P=$(pidof " + pkg + " 2>/dev/null)\n"
                + "if [ -z \"$P\" ]; then\n"
                + "  P=$(ps -A -o PID,ARGS 2>/dev/null | grep -F \"" + pkg + "\" | grep -v grep | awk '{print $1}')\n"
                + "fi\n"
                + "echo \"$P\"\n"
                + "echo WD_PID_END\n"
                + "echo WD_NET\n"
                + "for f in /proc/net/tcp /proc/net/tcp6 /proc/net/udp /proc/net/udp6; do\n"
                + "  echo FILE $f\n"
                + "  cat \"$f\" 2>/dev/null | head -n 500\n"
                + "done\n"
                + "echo WD_NET_DONE\n"
                + "exit 0\n";
    }

    private static String logScript(int uid, String since) {
        String cut = since == null ? "" : since.trim();
        if (cut.matches("[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}\\.[0-9]{3}")) {
            return "logcat -d -T \"" + cut + "\" --uid=" + uid + " 2>/dev/null | tail -n 200\nexit 0\n";
        }
        return "logcat -d -t 80 --uid=" + uid + " 2>/dev/null\nexit 0\n";
    }

    private static int uidOf(Context ctx, String pkg) {
        try {
            return ctx.getPackageManager().getApplicationInfo(pkg, 0).uid;
        } catch (PackageManager.NameNotFoundException ignored) {
            return -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static void countSockets(String dump, int uid, Snapshot snap) {
        if (dump == null || uid < 0) {
            return;
        }
        boolean udp = false;
        String[] lines = dump.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.startsWith("FILE ")) {
                udp = line.contains("/udp");
                continue;
            }
            String[] p = line.split("\\s+");
            if (p.length < 8 || !p[0].endsWith(":")) {
                continue;
            }
            String st = p[3];
            if (!uidMatches(p[7], uid)) {
                continue;
            }
            if (udp) {
                if ("01".equals(st)) {
                    snap.quic++;
                }
            } else if ("01".equals(st)) {
                snap.tcpLive++;
            } else if ("02".equals(st) || "08".equals(st)) {
                snap.tcpStuck++;
            }
        }
    }

    /** В /proc/net uid иногда склеен с хвостом. Берём ведущие цифры. */
    private static boolean uidMatches(String field, int uid) {
        if (field == null) {
            return false;
        }
        int n = 0;
        boolean any = false;
        for (int i = 0; i < field.length(); i++) {
            char c = field.charAt(i);
            if (c < '0' || c > '9') {
                break;
            }
            any = true;
            n = n * 10 + (c - '0');
        }
        return any && n == uid;
    }

    private static int countErrors(String log) {
        if (log == null || log.length() == 0) {
            return 0;
        }
        int n = 0;
        String[] lines = log.split("\n");
        for (int i = 0; i < lines.length; i++) {
            if (NET_ERR.matcher(lines[i]).find()) {
                n++;
            }
        }
        return n;
    }

    /** Метка времени logcat вида 01-01 12:00:00.000, чтобы следующий срез не перечитывал старое. */
    private static String newestStamp(String log) {
        if (log == null) {
            return "";
        }
        String found = "";
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\\.\\d{3})")
                .matcher(log);
        while (m.find()) {
            found = m.group(1);
        }
        return found;
    }

    private static String between(String raw, String from, String to) {
        if (raw == null) {
            return "";
        }
        int a = raw.indexOf(from);
        if (a < 0) {
            return "";
        }
        a += from.length();
        int b = raw.indexOf(to, a);
        if (b < 0) {
            b = raw.length();
        }
        return raw.substring(a, b);
    }
}
