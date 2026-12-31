package ru.nickstokes215.settings1plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.SystemClock;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.SSLException;

/**
 * Проверка Gemini из процесса модуля, не из SystemUI.
 * HTTP 429 и google.com/sorry — не провал: смотрим мобильный бэкенд и страну через YouTube или Cloudflare.
 * Успех начинается с «OK», чтобы возврат в приложение открывался.
 */
public final class GeminiProbe extends BroadcastReceiver {

    static final String ASK = "ru.nickstokes215.settings1plus.GEMINI_PROBE";
    static final String ANSWER = "ru.nickstokes215.settings1plus.GEMINI_RESULT";
    private static final Pattern GEMINI_CC = Pattern.compile(",2,1,200,\"([A-Z]{3})\"");
    private static final Pattern YT_CC = Pattern.compile("\"INNERTUBE_CONTEXT_GL\"\\s*:\\s*\"([A-Z]{2})\"");
    private static final Pattern YT_CC2 = Pattern.compile("\"GL\"\\s*:\\s*\"([A-Z]{2})\"");
    private static final Pattern CF_CC = Pattern.compile("loc=([A-Z]{2})");
    private static final String AGENT =
            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
    private static String cachedLine = "";
    private static long cachedAt;
    private static boolean cachedVpn;

    @Override
    public void onReceive(Context context, Intent intent) {
        Tr.attach(context);
        if (context == null || intent == null || !ASK.equals(intent.getAction())) {
            return;
        }
        final boolean fresh = intent.getIntExtra("fresh", 0) == 1;
        final String allow = intent.getStringExtra("allow");
        final Context app = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
        final PendingResult pending = goAsync();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String line = check(app, allow, fresh);
                    Intent back = new Intent(ANSWER);
                    back.setPackage("com.android.systemui");
                    back.putExtra("line", line);
                    back.putExtra("ready", line.startsWith("OK") ? "1" : "0");
                    app.sendBroadcast(back);
                } catch (Throwable ignored) {
                } finally {
                    pending.finish();
                }
            }
        }, "s1p-gemini").start();
    }

    /** Кнопка в модуле. Всегда свежая, без кэша. */
    static String report(Context ctx) {
        Tr.attach(ctx);
        return check(ctx, LiveFlag.get("vpn_gemini_allow", ""), true);
    }

    private static String check(Context ctx, String allow, boolean fresh) {
        Tr.attach(ctx);
        boolean vpn = vpnOn(ctx);
        long now = SystemClock.elapsedRealtime();
        if (!fresh && cachedLine.startsWith("OK") && cachedVpn == vpn && now - cachedAt < 60000L) {
            return cachedLine;
        }
        if (!online(ctx)) {
            return Tr.t("НЕТ СЕТИ");
        }
        long start = SystemClock.elapsedRealtime();
        Page page = loadGemini(false);
        if (page.timedOut) {
            sleep(1000);
            page = loadGemini(false);
        }
        String country = page.country;
        String source = country.length() == 0 ? "" : "Google";
        boolean limited = page.limited;
        if (limited || country.length() == 0) {
            String yt = youtubeCountry();
            if (yt.length() > 0) {
                country = yt;
                source = "YT";
            }
        }
        if (country.length() == 0) {
            String cf = cloudflareCountry();
            if (cf.length() > 0) {
                country = cf;
                source = "CF";
            }
        }
        boolean api = mobile();
        long ms = SystemClock.elapsedRealtime() - start;
        String line = verdict(page, country, source, api, allow, ms);
        if (line.startsWith("OK")) {
            cachedLine = line;
            cachedAt = SystemClock.elapsedRealtime();
            cachedVpn = vpn;
        }
        return line;
    }

    private static String verdict(Page page, String country, String source, boolean api, String allow, long ms) {
        String where = country.length() == 0 ? "" : country;
        if (source.length() > 0 && !"Google".equals(source) && where.length() > 0) {
            where = where + " (" + source + ")";
        }
        if (!page.limited && (page.badFlag || page.stub || blocked(country))) {
            return Tr.t("ЗАБЛОКИРОВАН • ") + (where.length() == 0 ? "?" : where) + " • " + ms + Tr.t(" мс");
        }
        if (blocked(country)) {
            return Tr.t("ЗАБЛОКИРОВАН • ") + where + " • " + ms + Tr.t(" мс");
        }
        if (allow != null && allow.trim().length() > 0 && country.length() > 0 && !listed(allow, country)) {
            return Tr.t("НЕ ТА СТРАНА • ") + where + Tr.t(" (нужны: ") + normalize(allow) + ") • " + ms + Tr.t(" мс");
        }
        if (country.length() > 0 && !api) {
            return Tr.t("API НЕДОСТУПЕН • ") + where + " • " + ms + Tr.t(" мс");
        }
        if (page.limited && api && country.length() > 0) {
            return Tr.t("OK ДОСТУПЕН (веб 429, API ок) • ") + where + " • " + ms + Tr.t(" мс");
        }
        if (page.limited && api) {
            return Tr.t("НЕЯСНО • HTTP 429, API ок, страна не определена • ") + ms + Tr.t(" мс");
        }
        if (country.length() == 0 && !page.goodFlag) {
            if (page.error.length() > 0) {
                return Tr.t("СЕТЬ • ") + clip(page.error) + " • " + ms + Tr.t(" мс");
            }
            return Tr.t("НЕЯСНО • HTTP ") + page.code + " • " + ms + Tr.t(" мс");
        }
        if (!api) {
            return Tr.t("API НЕДОСТУПЕН • ") + (where.length() == 0 ? "?" : where) + " • " + ms + Tr.t(" мс");
        }
        return Tr.t("OK ДОСТУПЕН • ") + (where.length() == 0 ? Tr.t("страна подходит") : where) + " • " + ms + Tr.t(" мс");
    }

    private static Page loadGemini(boolean unused) {
        Page page = new Page();
        HttpURLConnection connection = null;
        try {
            connection = open("https://gemini.google.com/app?hl=en", "GET", 8000, 10000);
            browser(connection);
            page.code = connection.getResponseCode();
            String finalUrl = connection.getURL() == null ? "" : connection.getURL().toString().toLowerCase(Locale.ROOT);
            page.limited = page.code == 429 || finalUrl.contains("google.com/sorry") || finalUrl.contains("/sorry/");
            String body = readEarly(connection, 256 * 1024, GEMINI_CC, 8 * 1024);
            Matcher matcher = GEMINI_CC.matcher(body);
            if (matcher.find()) {
                page.country = matcher.group(1);
            }
            page.badFlag = body.contains("45631641,null,false") || body.contains("\"45631641\":false");
            page.goodFlag = body.contains("45631641,null,true") || body.contains("\"45631641\":true");
            String low = body.toLowerCase(Locale.ROOT);
            page.stub = finalUrl.contains("/faq") || finalUrl.contains("not-available")
                    || low.contains("not supported in your country")
                    || low.contains("isn't currently supported")
                    || low.contains("isn’t currently supported");
            if (finalUrl.contains("consent.google.com")) {
                page.stub = true;
            }
        } catch (SocketTimeoutException e) {
            page.timedOut = true;
            page.error = "Read timed out";
        } catch (SSLException e) {
            page.error = "TLS";
        } catch (IOException e) {
            page.error = e.getMessage() == null ? Tr.t("сеть") : e.getMessage();
        } catch (Throwable t) {
            page.error = t.getClass().getSimpleName();
        } finally {
            close(connection);
        }
        return page;
    }

    private static String youtubeCountry() {
        HttpURLConnection connection = null;
        try {
            connection = open("https://www.youtube.com/?hl=en", "GET", 8000, 10000);
            connection.setRequestProperty("Cookie", "SOCS=CAI");
            connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
            connection.setRequestProperty("User-Agent", AGENT);
            connection.setRequestProperty("Connection", "close");
            connection.getResponseCode();
            String body = readEarly(connection, 256 * 1024, YT_CC, 64 * 1024);
            Matcher matcher = YT_CC.matcher(body);
            if (!matcher.find()) {
                matcher = YT_CC2.matcher(body);
                if (!matcher.find()) {
                    return "";
                }
            }
            return alpha3(matcher.group(1));
        } catch (Throwable t) {
            return "";
        } finally {
            close(connection);
        }
    }

    private static String cloudflareCountry() {
        HttpURLConnection connection = null;
        try {
            connection = open("https://www.cloudflare.com/cdn-cgi/trace", "GET", 4000, 4000);
            connection.setRequestProperty("Connection", "close");
            connection.getResponseCode();
            String body = readEarly(connection, 2048, CF_CC, 32);
            Matcher matcher = CF_CC.matcher(body);
            if (!matcher.find()) {
                return "";
            }
            return alpha3(matcher.group(1));
        } catch (Throwable t) {
            return "";
        } finally {
            close(connection);
        }
    }

    private static boolean mobile() {
        HttpURLConnection conn = null;
        try {
            conn = open("https://proactivebackend-pa.googleapis.com/", "HEAD", 5000, 5000);
            conn.setInstanceFollowRedirects(false);
            int code = conn.getResponseCode();
            if (code >= 100 && code <= 599) {
                return true;
            }
        } catch (Throwable ignored) {
        } finally {
            close(conn);
        }
        conn = null;
        try {
            conn = open("https://robinfrontend-pa.googleapis.com/", "HEAD", 5000, 5000);
            conn.setInstanceFollowRedirects(false);
            int code = conn.getResponseCode();
            return code >= 100 && code <= 599;
        } catch (Throwable t) {
            return false;
        } finally {
            close(conn);
        }
    }

    private static HttpURLConnection open(String url, String method, int connect, int read) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(connect);
        connection.setReadTimeout(read);
        connection.setInstanceFollowRedirects(true);
        connection.setUseCaches(false);
        return connection;
    }

    private static void browser(HttpURLConnection connection) {
        connection.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
        connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
        connection.setRequestProperty("Upgrade-Insecure-Requests", "1");
        connection.setRequestProperty("Sec-Fetch-Dest", "document");
        connection.setRequestProperty("Sec-Fetch-Mode", "navigate");
        connection.setRequestProperty("Sec-Fetch-Site", "none");
        connection.setRequestProperty("Cookie", "SOCS=CAI");
        connection.setRequestProperty("User-Agent", AGENT);
        connection.setRequestProperty("Connection", "close");
    }

    /** Читает чанками и обрывает, как только найден маркер и набран хотя бы minStop байт. */
    private static String readEarly(HttpURLConnection connection, int max, Pattern stop, int minStop) throws IOException {
        InputStream stream;
        try {
            int code = connection.getResponseCode();
            stream = code >= 200 && code < 400 ? connection.getInputStream() : connection.getErrorStream();
        } catch (IOException e) {
            stream = connection.getErrorStream();
            if (stream == null) {
                throw e;
            }
        }
        if (stream == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(8192);
        byte[] buf = new byte[8192];
        int total = 0;
        while (total < max) {
            int n = stream.read(buf);
            if (n < 0) {
                break;
            }
            sb.append(new String(buf, 0, n, java.nio.charset.StandardCharsets.UTF_8));
            total += n;
            if (total >= minStop && stop.matcher(sb).find()) {
                break;
            }
        }
        stream.close();
        return sb.toString();
    }

    static String alpha3(String code) {
        if (code == null) {
            return "";
        }
        String c = code.trim().toUpperCase(Locale.US);
        if (c.length() == 3) {
            return c;
        }
        if (c.length() != 2) {
            return "";
        }
        String hard = hard3(c);
        if (hard.length() > 0) {
            return hard;
        }
        try {
            String iso = new Locale("", c).getISO3Country();
            if (iso != null && iso.length() == 3) {
                return iso.toUpperCase(Locale.US);
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String hard3(String c) {
        if ("RU".equals(c)) return "RUS";
        if ("BY".equals(c)) return "BLR";
        if ("CN".equals(c)) return "CHN";
        if ("HK".equals(c)) return "HKG";
        if ("MO".equals(c)) return "MAC";
        if ("IR".equals(c)) return "IRN";
        if ("KP".equals(c)) return "PRK";
        if ("SY".equals(c)) return "SYR";
        if ("CU".equals(c)) return "CUB";
        if ("US".equals(c)) return "USA";
        if ("DE".equals(c)) return "DEU";
        if ("NL".equals(c)) return "NLD";
        if ("GB".equals(c)) return "GBR";
        if ("FI".equals(c)) return "FIN";
        if ("PL".equals(c)) return "POL";
        if ("FR".equals(c)) return "FRA";
        if ("SE".equals(c)) return "SWE";
        if ("CH".equals(c)) return "CHE";
        if ("JP".equals(c)) return "JPN";
        if ("SG".equals(c)) return "SGP";
        return "";
    }

    private static boolean blocked(String country) {
        if (country == null || country.length() == 0) {
            return false;
        }
        return "RUS".equals(country) || "BLR".equals(country) || "CHN".equals(country)
                || "HKG".equals(country) || "MAC".equals(country) || "IRN".equals(country)
                || "PRK".equals(country) || "SYR".equals(country) || "CUB".equals(country);
    }

    private static boolean listed(String raw, String country) {
        String[] parts = raw.toUpperCase(Locale.ROOT).split("[,;\\s]+");
        for (int i = 0; i < parts.length; i++) {
            if (country.equals(alpha3(parts[i]))) {
                return true;
            }
        }
        return false;
    }

    private static String normalize(String raw) {
        String[] parts = raw.toUpperCase(Locale.ROOT).split("[,;\\s]+");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            String code = alpha3(parts[i]);
            if (code.length() == 0) {
                continue;
            }
            if (out.length() > 0) {
                out.append(", ");
            }
            out.append(code);
        }
        return out.length() == 0 ? raw.trim() : out.toString();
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

    private static void close(HttpURLConnection connection) {
        if (connection == null) {
            return;
        }
        try {
            connection.disconnect();
        } catch (Throwable ignored) {
        }
    }

    private static void sleep(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    private static String clip(String msg) {
        String flat = msg.replace('\n', ' ').trim();
        return flat.length() > 80 ? flat.substring(0, 80) : flat;
    }

    private static final class Page {
        int code;
        String country = "";
        String error = "";
        boolean limited;
        boolean badFlag;
        boolean goodFlag;
        boolean stub;
        boolean timedOut;
    }
}
