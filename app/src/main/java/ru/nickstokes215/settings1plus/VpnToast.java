package ru.nickstokes215.settings1plus;

import android.app.ActivityManager;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.SystemClock;
import android.widget.Toast;

/**
 * Тост, если открыто приложение из списка, а VPN не включён.
 * Список пакетов хранит модуль. Проверка идёт из Интерфейса, отдельная область на сами приложения не нужна.
 */
public final class VpnToast {

    private static long lastAt;
    private static String lastPkg = "";

    private VpnToast() {
    }

    public static void tick(Context ctx) {
        if (ctx == null) {
            return;
        }
        String raw = LiveFlag.get("vpn_pkgs", "");
        if (raw.trim().length() == 0) {
            return;
        }
        String pkg = front(ctx);
        if (pkg.length() == 0 || pkg.equals(lastPkg)) {
            return;
        }
        lastPkg = pkg;
        if (!listed(raw, pkg) || vpnOn(ctx)) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastAt < 6000L) {
            return;
        }
        lastAt = now;
        try {
            Toast.makeText(ctx.getApplicationContext(),
                    "Без VPN это приложение не заработает. Включи VPN и открой его снова.",
                    Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) {
        }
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
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) {
                return "";
            }
            java.util.List<ActivityManager.RunningTaskInfo> tasks = am.getRunningTasks(1);
            if (tasks == null || tasks.isEmpty() || tasks.get(0).topActivity == null) {
                return "";
            }
            return tasks.get(0).topActivity.getPackageName();
        } catch (Throwable t) {
            return "";
        }
    }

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
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
