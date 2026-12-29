package ru.nickstokes215.settings1plus;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.SystemClock;
import android.widget.Toast;

/**
 * Тост или маскировка, если открыто приложение из списка, а VPN не включён.
 * Маскировка гасит его, открывает клиент и возвращает приложение, когда туннель поднялся.
 */
public final class VpnToast {

    private static final String DEFAULT =
            "Без VPN это приложение не заработает. Включи VPN и открой его снова.";
    private static long lastAt;
    private static String lastPkg = "";
    private static String waiting = "";

    private VpnToast() {
    }

    public static void tick(Context ctx) {
        if (ctx == null) {
            return;
        }
        String raw = LiveFlag.get("vpn_pkgs", "");
        if (raw.trim().length() == 0) {
            waiting = "";
            return;
        }
        boolean mask = "1".equals(LiveFlag.get("vpn_mask", "0"));
        if (mask && waiting.length() > 0 && vpnOn(ctx)) {
            String back = waiting;
            waiting = "";
            ask(ctx, "", back);
            return;
        }
        String pkg = front(ctx);
        if (pkg.length() == 0 || pkg.equals(lastPkg)) {
            return;
        }
        lastPkg = pkg;
        if (!listed(raw, pkg) || vpnOn(ctx) || !safe(pkg)) {
            return;
        }
        if (mask) {
            if (pkg.equals(waiting) || pkg.equals(client())) {
                return;
            }
            waiting = pkg;
            ask(ctx, pkg, client());
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastAt < 6000L) {
            return;
        }
        lastAt = now;
        String text = LiveFlag.get("vpn_toast", "").trim();
        if (text.length() == 0) {
            text = DEFAULT;
        }
        try {
            Toast.makeText(ctx.getApplicationContext(), text, Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) {
        }
    }

    private static void ask(Context ctx, String kill, String open) {
        try {
            Intent intent = new Intent(VpnMask.ACTION);
            intent.setPackage("ru.nickstokes215.settings1plus");
            intent.putExtra("kill", kill == null ? "" : kill);
            intent.putExtra("open", open == null ? "" : open);
            intent.addFlags(0x00000020);
            ctx.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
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
