package ru.nickstokes215.settings1plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.SystemClock;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Честная проверка YouTube: сайт, googlevideo и кусок реального потока.
 * Запрос идёт из процесса модуля. ICMP не используется.
 * Первая строка ответа начинается с «OK», если видео можно смотреть.
 */
public final class YouTubeProbe extends BroadcastReceiver {

    static final String ASK = "ru.nickstokes215.settings1plus.YOUTUBE_PROBE";
    static final String ANSWER = "ru.nickstokes215.settings1plus.YOUTUBE_RESULT";
    private static final String AGENT =
            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
    private static final Pattern YT_CC = Pattern.compile("\"INNERTUBE_CONTEXT_GL\"\\s*:\\s*\"([A-Z]{2})\"");
    private static final Pattern YT_CC2 = Pattern.compile("\"GL\"\\s*:\\s*\"([A-Z]{2})\"");
    private static final Pattern GGC = Pattern.compile("=>\\s*([A-Za-z0-9._-]{3,40})");
    private static final Pattern VIDEO = Pattern.compile("https:[^\"\\\\]*googlevideo\\.com[^\"\\\\]*");
    private static final String PLAYER =
            "{\"videoId\":\"jNQXAC9IVRw\",\"context\":{\"client\":{\"clientName\":\"IOS\",\"clientVersion\":\"19.45.4\",\"hl\":\"en\",\"gl\":\"US\"}}}";

    @Override
    public void onReceive(Context context, Intent intent) {
        Tr.attach(context);
        if (context == null || intent == null || !ASK.equals(intent.getAction())) {
            return;
        }
        final Context app = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
        final PendingResult pending = goAsync();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String line = report(app);
                    Intent back = new Intent(ANSWER);
                    back.setPackage("com.android.systemui");
                    back.putExtra("line", line);
                    back.putExtra("ready", first(line).startsWith("OK") ? "1" : "0");
                    app.sendBroadcast(back);
                } catch (Throwable ignored) {
                } finally {
                    pending.finish();
                }
            }
        }, "s1p-youtube").start();
    }

    static String report(Context ctx) {
        Tr.attach(ctx);
        String pkg = clientPkg();
        String label = "";
        boolean installed = false;
        boolean custom = !"com.google.android.youtube".equals(pkg);
        try {
            PackageManager pm = ctx.getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            installed = info.enabled;
            CharSequence name = pm.getApplicationLabel(info);
            label = name == null ? pkg : name.toString();
        } catch (Throwable ignored) {
        }
        if (!online(ctx)) {
            return Tr.t("НЕТ СЕТИ\nКлиент: ") + (label.length() == 0 ? pkg : label);
        }
        long start = SystemClock.elapsedRealtime();
        Hit web = web();
        if (web.dpi && web.bytes < 64 * 1024) {
            return finish(ctx, Tr.t("БЛОК DPI • обрыв TLS/TCP • ") + (SystemClock.elapsedRealtime() - start) + Tr.t(" мс"),
                    pkg, label, installed, custom, "", "", -1, start);
        }
        String ggc = ggc();
        boolean cdnDead = ggc.length() == 0;
        Stream stream = stream();
        long ms = SystemClock.elapsedRealtime() - start;
        String country = web.country;
        String head;
        if (stream.kbps >= 180) {
            head = Tr.t("OK ДОСТУПЕН • ") + place(country, ggc) + " • " + stream.kbps + Tr.t(" КБ/с • ") + ms + Tr.t(" мс");
        } else if (stream.kbps >= 0 && stream.kbps < 180 && stream.bytes >= 64 * 1024) {
            head = Tr.t("ЗАМЕДЛЕН • ") + place(country, ggc) + " • " + stream.kbps + Tr.t(" КБ/с • ") + ms + Tr.t(" мс");
        } else if (stream.dpi || (cdnDead && web.ok)) {
            if (stream.dpi) {
                head = Tr.t("БЛОК DPI • обрыв TLS/TCP • ") + ms + Tr.t(" мс");
            } else {
                head = Tr.t("БЛОК ВИДЕО CDN • ") + place(country, "") + Tr.t(" • googlevideo не отвечает • ") + ms + Tr.t(" мс");
            }
        } else if (!stream.gotUrl && !cdnDead && (web.ok || web.limited)) {
            head = Tr.t("OK ДОСТУПЕН • ") + place(country, ggc) + Tr.t(" • CDN ок, поток не замерен • ") + ms + Tr.t(" мс");
        } else if (!web.ok && web.error.length() > 0) {
            head = Tr.t("СЕТЬ • ") + clip(web.error) + " • " + ms + Tr.t(" мс");
        } else if (cdnDead) {
            head = Tr.t("БЛОК ВИДЕО CDN • ") + place(country, "") + Tr.t(" • googlevideo не отвечает • ") + ms + Tr.t(" мс");
        } else {
            head = Tr.t("СЕТЬ • нет ответа • ") + ms + Tr.t(" мс");
        }
        return finish(ctx, head, pkg, label, installed, custom, country, ggc, stream.kbps, start);
    }

    private static String finish(Context ctx, String head, String pkg, String label, boolean installed,
                                 boolean custom, String country, String ggc, int kbps, long start) {
                                     Tr.attach(ctx);
        boolean vpn = vpnOn(ctx);
        StringBuilder out = new StringBuilder(head);
        String who = label.length() == 0 ? pkg : label + " (" + pkg + ")";
        out.append("\nКлиент: ").append(who).append(installed ? " — установлен" : " — не найден");
        if (custom) {
            out.append("\nВ раздельном туннеле нужен именно ").append(pkg);
            out.append(". Для ReVanced ещё и MicroG.");
        }
        String before = "";
        int beforeKbps = -1;
        try {
            android.content.SharedPreferences prefs = ctx.getSharedPreferences(TargetStore.PREF, Context.MODE_PRIVATE);
            if (!vpn) {
                prefs.edit().putString("yt_before", head).putString("yt_cc", country)
                        .putInt("yt_kbps", kbps).putLong("yt_at", System.currentTimeMillis()).apply();
            } else {
                before = prefs.getString("yt_before", "");
                beforeKbps = prefs.getInt("yt_kbps", -1);
            }
        } catch (Throwable ignored) {
        }
        if (vpn && before != null && before.length() > 0) {
            out.append("\nБез VPN → через VPN: ").append(compare(before, head, beforeKbps, kbps));
        } else if (vpn) {
            out.append("\nЗамера без VPN ещё не было.");
        }
        return out.toString();
    }

    private static String compare(String before, String now, int was, int became) {
        boolean wasBad = before.contains("БЛОК") || before.contains("ЗАМЕДЛЕН") || before.startsWith("СЕТЬ") || before.startsWith("НЕТ");
        boolean nowOk = now.startsWith("OK");
        boolean nowBad = now.contains("БЛОК") || now.contains("ЗАМЕДЛЕН");
        if (wasBad && nowOk) {
            return Tr.t("VPN открыл видео") + speeds(was, became);
        }
        if (!wasBad && nowOk && became > was + 80 && was >= 0) {
            return Tr.t("скорость выросла") + speeds(was, became);
        }
        if (now.contains("ЗАМЕДЛЕН") || (nowOk && became >= 0 && became < 180)) {
            return Tr.t("VPN есть, но поток всё ещё медленный. Проверь туннель для клиента и домен googlevideo.com");
        }
        if (now.contains("ВИДЕО CDN")) {
            return Tr.t("сайт открылся, а googlevideo.com нет. Добавь домен в правила VPN");
        }
        if (!wasBad && nowBad) {
            return Tr.t("до VPN работало, после включения связь пропала");
        }
        if (nowOk && !wasBad) {
            return Tr.t("и без VPN уже играло");
        }
        return Tr.t("текущий замер: ") + first(now);
    }

    private static String speeds(int was, int became) {
        if (was < 0 || became < 0) {
            return "";
        }
        return " (" + was + " → " + became + Tr.t(" КБ/с)");
    }

    private static Hit web() {
        Hit hit = new Hit();
        HttpURLConnection connection = null;
        try {
            connection = open("https://www.youtube.com/?hl=en", 8000, 10000);
            connection.setRequestProperty("Cookie", "SOCS=CAI");
            connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
            connection.setRequestProperty("User-Agent", AGENT);
            connection.setRequestProperty("Connection", "close");
            hit.code = connection.getResponseCode();
            String url = connection.getURL() == null ? "" : connection.getURL().toString();
            hit.limited = hit.code == 429 || url.contains("google.com/sorry");
            String body = read(connection, 256 * 1024, 64 * 1024, YT_CC);
            hit.bytes = body.length();
            Matcher matcher = YT_CC.matcher(body);
            if (!matcher.find()) {
                matcher = YT_CC2.matcher(body);
            }
            if (matcher.find()) {
                hit.country = GeminiProbe.alpha3(matcher.group(1));
            }
            hit.ok = hit.bytes >= 64 * 1024 || hit.limited || hit.country.length() > 0;
        } catch (Throwable t) {
            hit.dpi = true;
            hit.error = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
        } finally {
            close(connection);
        }
        return hit;
    }

    private static String ggc() {
        HttpURLConnection connection = null;
        try {
            connection = open("https://redirector.googlevideo.com/report_mapping", 6000, 6000);
            connection.setRequestProperty("Connection", "close");
            connection.getResponseCode();
            String body = read(connection, 8192, 16, GGC);
            Matcher matcher = GGC.matcher(body);
            if (matcher.find()) {
                return matcher.group(1);
            }
            String flat = body.replace('\n', ' ').trim();
            return flat.length() > 24 ? flat.substring(0, 24) : flat;
        } catch (Throwable t) {
            return "";
        } finally {
            close(connection);
        }
    }

    private static Stream stream() {
        Stream stream = new Stream();
        String url = playerUrl();
        if (url.length() == 0) {
            stream.gotUrl = false;
            thumb();
            return stream;
        }
        stream.gotUrl = true;
        HttpURLConnection connection = null;
        try {
            connection = open(url, 6000, 8000);
            connection.setRequestProperty("Range", "bytes=0-524287");
            connection.setRequestProperty("Connection", "close");
            connection.getResponseCode();
            long began = SystemClock.elapsedRealtime();
            int bytes = count(connection, 512 * 1024);
            long took = Math.max(1L, SystemClock.elapsedRealtime() - began);
            stream.bytes = bytes;
            stream.kbps = (int) ((bytes / 1024.0) / (took / 1000.0));
            if (bytes < 64 * 1024) {
                stream.dpi = true;
                stream.kbps = Math.max(0, stream.kbps);
            }
        } catch (Throwable t) {
            stream.dpi = true;
        } finally {
            close(connection);
        }
        return stream;
    }

    private static String playerUrl() {
        HttpURLConnection connection = null;
        try {
            connection = open("https://www.youtube.com/youtubei/v1/player?prettyPrint=false", 6000, 6000);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Connection", "close");
            connection.setRequestProperty("User-Agent", AGENT);
            byte[] body = PLAYER.getBytes(StandardCharsets.UTF_8);
            OutputStream out = connection.getOutputStream();
            out.write(body);
            out.close();
            String text = read(connection, 350 * 1024, 32, VIDEO);
            if (text.contains("LOGIN_REQUIRED") || connection.getResponseCode() == 429) {
                return "";
            }
            Matcher matcher = VIDEO.matcher(text);
            if (!matcher.find()) {
                return "";
            }
            return matcher.group(0).replace("\\u0026", "&").replace("\\/", "/");
        } catch (Throwable t) {
            return "";
        } finally {
            close(connection);
        }
    }

    private static boolean thumb() {
        HttpURLConnection connection = null;
        try {
            connection = open("https://i.ytimg.com/vi/jNQXAC9IVRw/hqdefault.jpg", 6000, 6000);
            connection.setRequestProperty("Connection", "close");
            connection.getResponseCode();
            return count(connection, 256 * 1024) > 4096;
        } catch (Throwable t) {
            return false;
        } finally {
            close(connection);
        }
    }

    private static String clientPkg() {
        String raw = LiveFlag.get("vpn_yt_pkgs", "").trim();
        if (raw.length() == 0) {
            return "com.google.android.youtube";
        }
        String[] parts = raw.split("[,;\\s]+");
        for (int i = 0; i < parts.length; i++) {
            String pkg = parts[i].trim();
            if (pkg.length() > 2 && pkg.indexOf('.') > 0) {
                return pkg;
            }
        }
        return "com.google.android.youtube";
    }

    private static HttpURLConnection open(String url, int connect, int read) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(connect);
        connection.setReadTimeout(read);
        connection.setInstanceFollowRedirects(true);
        connection.setUseCaches(false);
        return connection;
    }

    private static String read(HttpURLConnection connection, int max, int minStop, Pattern stop) throws Exception {
        int code = connection.getResponseCode();
        InputStream stream = code >= 200 && code < 400 ? connection.getInputStream() : connection.getErrorStream();
        if (stream == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        byte[] buf = new byte[8192];
        int total = 0;
        while (total < max) {
            int n = stream.read(buf);
            if (n < 0) {
                break;
            }
            sb.append(new String(buf, 0, n, StandardCharsets.UTF_8));
            total += n;
            if (stop != null && total >= minStop && stop.matcher(sb).find()) {
                break;
            }
        }
        stream.close();
        return sb.toString();
    }

    private static int count(HttpURLConnection connection, int max) throws Exception {
        int code = connection.getResponseCode();
        InputStream stream = code >= 200 && code < 400 ? connection.getInputStream() : connection.getErrorStream();
        if (stream == null) {
            return 0;
        }
        byte[] buf = new byte[8192];
        int total = 0;
        while (total < max) {
            int n = stream.read(buf);
            if (n < 0) {
                break;
            }
            total += n;
        }
        stream.close();
        return total;
    }

    private static String place(String country, String ggc) {
        String cc = country == null || country.length() == 0 ? "?" : country;
        if (ggc == null || ggc.length() == 0) {
            return cc;
        }
        String node = ggc.length() > 8 ? ggc.substring(0, 8) : ggc;
        return cc + " (" + node + ")";
    }

    private static boolean online(Context ctx) {
        Tr.attach(ctx);
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return false;
            }
            Network net = cm.getActiveNetwork();
            if (net == null) {
                return false;
            }
            NetworkCapabilities caps = cm.getNetworkCapabilities(net);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Throwable t) {
            return true;
        }
    }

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
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static String first(String raw) {
        if (raw == null) {
            return "";
        }
        int nl = raw.indexOf('\n');
        return nl > 0 ? raw.substring(0, nl).trim() : raw.trim();
    }

    private static String clip(String msg) {
        String flat = msg.replace('\n', ' ').trim();
        return flat.length() > 80 ? flat.substring(0, 80) : flat;
    }

    private static void close(HttpURLConnection connection) {
        if (connection == null) {
            return;
        }
        try {
            connection.disconnect();
        } catch (Throwable ignored) {
        }
    }

    private static final class Hit {
        int code;
        int bytes;
        String country = "";
        String error = "";
        boolean ok;
        boolean limited;
        boolean dpi;
    }

    private static final class Stream {
        boolean gotUrl;
        boolean dpi;
        int bytes;
        int kbps = -1;
    }
}
