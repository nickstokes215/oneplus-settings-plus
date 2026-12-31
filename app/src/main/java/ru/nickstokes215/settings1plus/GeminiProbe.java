package ru.nickstokes215.settings1plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.SSLException;

/**
 * Проверка Gemini из процесса модуля, не из SystemUI.
 * HEAD на gemini.google.com врёт: из заблокированной страны тоже приходит 200 и заглушка.
 * Здесь читается страна, которую сам Google вписал в страницу, и отдельно стучится мобильный бэкенд.
 */
public final class GeminiProbe extends BroadcastReceiver {

    static final String ASK = "ru.nickstokes215.settings1plus.GEMINI_PROBE";
    static final String ANSWER = "ru.nickstokes215.settings1plus.GEMINI_RESULT";
    private static final Pattern COUNTRY = Pattern.compile(",2,1,200,\"([A-Z]{3})\"");
    private static final String AGENT =
            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null || !ASK.equals(intent.getAction())) {
            return;
        }
        final int timeout = intent.getIntExtra("timeout", 7000);
        final String allow = intent.getStringExtra("allow");
        final Context app = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
        final PendingResult pending = goAsync();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String line = check(app, timeout, allow);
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

    /** Кнопка в модуле. Та же проверка, что и при возврате в Gemini. */
    static String report(Context ctx) {
        return check(ctx, 7000, LiveFlag.get("vpn_gemini_allow", ""));
    }

    private static String check(Context ctx, int timeoutMs, String allow) {
        int timeout = timeoutMs < 2500 ? 2500 : Math.min(timeoutMs, 12000);
        if (!online(ctx)) {
            return "НЕТ СЕТИ";
        }
        long start = SystemClock.elapsedRealtime();
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL("https://gemini.google.com/app?hl=en").openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(timeout);
            connection.setReadTimeout(timeout);
            connection.setInstanceFollowRedirects(true);
            connection.setUseCaches(false);
            connection.setRequestProperty("Cookie", "SOCS=CAI");
            connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
            connection.setRequestProperty("User-Agent", AGENT);
            connection.setRequestProperty("Connection", "close");
            int code = connection.getResponseCode();
            String finalUrl = connection.getURL() == null ? "" : connection.getURL().toString();
            String body = readLimited(connection);
            long ms = SystemClock.elapsedRealtime() - start;
            if (finalUrl.toLowerCase(java.util.Locale.ROOT).contains("consent.google.com")) {
                return "CONSENT " + ms + " мс";
            }
            String country = "";
            Matcher matcher = COUNTRY.matcher(body);
            if (matcher.find()) {
                country = matcher.group(1);
            }
            boolean badFlag = body.contains("45631641,null,false") || body.contains("\"45631641\":false");
            boolean goodFlag = body.contains("45631641,null,true") || body.contains("\"45631641\":true");
            String low = body.toLowerCase(java.util.Locale.ROOT);
            boolean stub = finalUrl.contains("/faq") || finalUrl.contains("not-available")
                    || low.contains("not supported in your country")
                    || low.contains("isn't currently supported")
                    || low.contains("isn’t currently supported");
            if (blocked(country) || badFlag || stub) {
                return "ГЕО " + (country.length() == 0 ? "?" : country) + ", HTTP " + code + ", " + ms + " мс";
            }
            if (country.length() == 0 && !goodFlag) {
                return "НЕЯСНО HTTP " + code + ", " + ms + " мс";
            }
            if (allow != null && allow.trim().length() > 0 && country.length() > 0 && !listed(allow, country)) {
                return "НЕ ТА СТРАНА " + country + ", " + ms + " мс";
            }
            if (!mobile()) {
                return "ВЕБ " + (country.length() == 0 ? "ок" : country) + ", мобильный бэкенд молчит, " + ms + " мс";
            }
            return "OK " + (country.length() == 0 ? "страна подходит" : country) + ", HTTP " + code + ", " + ms + " мс";
        } catch (SSLException e) {
            return "TLS";
        } catch (IOException e) {
            String msg = e.getMessage();
            return "СЕТЬ " + (msg == null ? "" : clip(msg));
        } catch (Throwable t) {
            return t.getClass().getSimpleName();
        } finally {
            if (connection != null) {
                try {
                    connection.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static boolean mobile() {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL("https://proactivebackend-pa.googleapis.com/").openConnection();
            conn.setRequestMethod("HEAD");
            conn.setConnectTimeout(4000);
            conn.setReadTimeout(4000);
            conn.setInstanceFollowRedirects(false);
            conn.setUseCaches(false);
            conn.setRequestProperty("Connection", "close");
            int code = conn.getResponseCode();
            return code >= 100 && code <= 599;
        } catch (Throwable t) {
            return false;
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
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
        String[] parts = raw.toUpperCase(java.util.Locale.ROOT).split("[,;\\s]+");
        for (int i = 0; i < parts.length; i++) {
            if (country.equals(parts[i].trim())) {
                return true;
            }
        }
        return false;
    }

    private static boolean online(Context ctx) {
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

    private static String readLimited(HttpURLConnection connection) throws IOException {
        java.io.InputStream stream;
        try {
            int code = connection.getResponseCode();
            stream = code >= 200 && code < 400 ? connection.getInputStream() : connection.getErrorStream();
        } catch (IOException e) {
            stream = connection.getErrorStream();
        }
        if (stream == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(16384);
        BufferedReader reader = new BufferedReader(new InputStreamReader(stream, "UTF-8"));
        char[] buf = new char[8192];
        int total = 0;
        int max = 1024 * 1024;
        while (total < max) {
            int n = reader.read(buf);
            if (n < 0) {
                break;
            }
            sb.append(buf, 0, n);
            total += n;
        }
        reader.close();
        return sb.toString();
    }

    private static String clip(String msg) {
        String flat = msg.replace('\n', ' ').trim();
        return flat.length() > 80 ? flat.substring(0, 80) : flat;
    }
}
