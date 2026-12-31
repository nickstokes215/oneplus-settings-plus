package ru.nickstokes215.settings1plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.SystemClock;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

import javax.net.ssl.SSLException;

/**
 * Проверка адреса через HTTPS HEAD из процесса модуля.
 * ICMP через tun молчит: прокси не возит его, Fake-IP не пингуется, Cloudflare его режет.
 * Любой HTTP-код от 100 до 599, включая 403, значит что TLS и сайт через текущий маршрут живы.
 */
public final class HttpsProbe extends BroadcastReceiver {

    static final String ASK = "ru.nickstokes215.settings1plus.HTTPS_PROBE";
    static final String ANSWER = "ru.nickstokes215.settings1plus.HTTPS_RESULT";

    @Override
    public void onReceive(Context context, Intent intent) {
        Tr.attach(context);
        if (context == null || intent == null || !ASK.equals(intent.getAction())) {
            return;
        }
        final String hosts = intent.getStringExtra("hosts");
        final int timeout = intent.getIntExtra("timeout", 5000);
        final Context app = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
        final PendingResult pending = goAsync();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String bad = firstSilent(app, hosts, timeout);
                    Intent back = new Intent(ANSWER);
                    back.setPackage("com.android.systemui");
                    back.putExtra("bad", bad == null ? "" : bad);
                    back.putExtra("report", lastReport);
                    back.putExtra("line", lastReport);
                    app.sendBroadcast(back);
                } catch (Throwable ignored) {
                } finally {
                    pending.finish();
                }
            }
        }, "s1p-https").start();
    }

    private static volatile String lastReport = "";

    /** Пустая строка, если все адреса ответили. Иначе первый молчащий. */
    static String firstSilent(Context ctx, String raw, int timeoutMs) {
        Tr.attach(ctx);
        String report = run(ctx, raw, timeoutMs);
        int at = report.indexOf("МОЛЧИТ ");
        if (at < 0) {
            return "";
        }
        int start = at + "МОЛЧИТ ".length();
        int end = report.indexOf(':', start);
        if (end < 0) {
            end = report.indexOf('\n', start);
        }
        if (end < 0) {
            end = report.length();
        }
        return report.substring(start, end).trim();
    }

    static String report(Context ctx, String raw) {
        Tr.attach(ctx);
        return run(ctx, raw, 5000);
    }

    private static String run(Context ctx, String raw, int timeoutMs) {
        Tr.attach(ctx);
        String list = raw == null ? "" : raw.trim();
        if (list.length() == 0) {
            lastReport = "Список адресов пуст.";
            return lastReport;
        }
        int timeout = timeoutMs < 1500 ? 1500 : Math.min(timeoutMs, 10000);
        boolean vpn = vpnHere(ctx);
        StringBuilder out = new StringBuilder();
        out.append(vpn ? "Трафик приложения идёт через VPN.\n" : "VPN для этого приложения не виден.\n");
        String[] parts = list.split("[,;\\s]+");
        int seen = 0;
        int gap = 0;
        try {
            gap = Integer.parseInt(LiveFlag.get("vpn_ping_gap", "1"));
        } catch (Throwable ignored) {
        }
        if (gap < 0) {
            gap = 0;
        }
        if (gap > 5) {
            gap = 5;
        }
        for (int i = 0; i < parts.length; i++) {
            String host = parts[i].trim();
            if (!host.matches("[A-Za-z0-9._:/?-]{1,120}")) {
                continue;
            }
            if (seen > 0 && gap > 0) {
                try {
                    Thread.sleep(gap * 1000L);
                } catch (InterruptedException ignored) {
                }
            }
            seen++;
            Hit hit = head(host, timeout);
            if (hit.code >= 100 && hit.code <= 599) {
                out.append(host).append(": HTTP ").append(hit.code).append(", ").append(hit.ms).append(" мс\n");
            } else {
                out.append("МОЛЧИТ ").append(host).append(": ").append(hit.error).append('\n');
            }
        }
        if (seen == 0) {
            lastReport = "В списке нет адреса. Пиши домен, например grok.com.";
            return lastReport;
        }
        lastReport = out.toString().trim();
        return lastReport;
    }

    private static boolean vpnHere(Context ctx) {
        Tr.attach(ctx);
        if (ctx == null) {
            return false;
        }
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
            return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
        } catch (Throwable t) {
            return false;
        }
    }

    private static final class Hit {
        int code = -1;
        long ms;
        String error = "нет ответа";
    }

    private static Hit head(String rawHost, int timeoutMs) {
        Hit hit = new Hit();
        String target = rawHost.startsWith("http://") || rawHost.startsWith("https://")
                ? rawHost : "https://" + rawHost;
        HttpURLConnection connection = null;
        long start = SystemClock.elapsedRealtime();
        try {
            connection = (HttpURLConnection) new URL(target).openConnection();
            connection.setRequestMethod("HEAD");
            connection.setConnectTimeout(timeoutMs);
            connection.setReadTimeout(timeoutMs);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setRequestProperty("Connection", "close");
            connection.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36");
            hit.code = connection.getResponseCode();
            hit.ms = SystemClock.elapsedRealtime() - start;
            if (hit.code < 100) {
                hit.error = Tr.t("код ") + hit.code;
            }
        } catch (SSLException e) {
            hit.ms = SystemClock.elapsedRealtime() - start;
            hit.error = "TLS";
        } catch (IOException e) {
            hit.ms = SystemClock.elapsedRealtime() - start;
            String msg = e.getMessage();
            hit.error = msg == null || msg.length() == 0 ? Tr.t("сеть") : clip(msg);
        } catch (Throwable t) {
            hit.ms = SystemClock.elapsedRealtime() - start;
            hit.error = t.getClass().getSimpleName();
        } finally {
            if (connection != null) {
                try {
                    connection.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
        return hit;
    }

    private static String clip(String msg) {
        String flat = msg.replace('\n', ' ').trim();
        if (flat.length() > 80) {
            return flat.substring(0, 80);
        }
        return flat;
    }
}
