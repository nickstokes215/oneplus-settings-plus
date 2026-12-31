package ru.nickstokes215.settings1plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Короткий замер скорости после удачной проверки VPN.
 * Качается около мегабайта по HTTPS, без ICMP. Пустая строка — замер не удался, приложение всё равно открывается.
 */
public final class SpeedProbe extends BroadcastReceiver {

    static final String ASK = "ru.nickstokes215.settings1plus.SPEED_PROBE";
    static final String ANSWER = "ru.nickstokes215.settings1plus.SPEED_RESULT";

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
                    String line = measure();
                    Intent back = new Intent(ANSWER);
                    back.setPackage("com.android.systemui");
                    back.putExtra("line", line);
                    app.sendBroadcast(back);
                } catch (Throwable ignored) {
                } finally {
                    pending.finish();
                }
            }
        }, "s1p-speed").start();
    }

    static String measure() {
        String line = pull("https://speed.cloudflare.com/__down?bytes=1000000");
        if (line.length() == 0) {
            line = pull("https://proof.ovh.net/files/1Mb.dat");
        }
        return line;
    }

    private static String pull(String url) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(12000);
            connection.setUseCaches(false);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("Connection", "close");
            int code = connection.getResponseCode();
            if (code < 200 || code >= 400) {
                return "";
            }
            InputStream stream = connection.getInputStream();
            byte[] buf = new byte[8192];
            int total = 0;
            long began = SystemClock.elapsedRealtime();
            while (total < 1000000) {
                int n = stream.read(buf);
                if (n < 0) {
                    break;
                }
                total += n;
            }
            stream.close();
            long took = Math.max(1L, SystemClock.elapsedRealtime() - began);
            if (total < 64 * 1024) {
                return "";
            }
            double mbit = (total * 8.0) / (took / 1000.0) / 1000000.0;
            if (mbit >= 10) {
                return Tr.t("Скорость около ") + Math.round(mbit) + Tr.t(" Мбит/с");
            }
            return Tr.t("Скорость около ") + (Math.round(mbit * 10.0) / 10.0) + Tr.t(" Мбит/с");
        } catch (Throwable t) {
            return "";
        } finally {
            if (connection != null) {
                try {
                    connection.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
