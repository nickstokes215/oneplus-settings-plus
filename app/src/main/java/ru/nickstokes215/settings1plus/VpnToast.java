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
    private static boolean hooked;

    private VpnToast() {
    }

    public static void install(ClassLoader loader) {
        if (hooked || loader == null) {
            return;
        }
        hooked = true;
        watchName(loader, "android.app.TaskStackListener");
        watchName(loader, "com.android.systemui.shared.system.TaskStackChangeListener");
        try {
            XposedBridge.hookAllMethods(ClassLoader.class, "loadClass", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args == null || param.args.length == 0 || !(param.args[0] instanceof String)) {
                        return;
                    }
                    String name = (String) param.args[0];
                    if (name.indexOf("TaskStackChangeListener") < 0 && name.indexOf("TaskStackListener") < 0) {
                        return;
                    }
                    if (param.getResult() instanceof Class) {
                        watch((Class<?>) param.getResult());
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void watchName(ClassLoader loader, String name) {
        try {
            watch(Class.forName(name, false, loader));
        } catch (Throwable ignored) {
        }
    }

    private static final java.util.HashSet<String> SEEN = new java.util.HashSet<String>();

    private static void watch(Class<?> type) {
        if (type == null) {
            return;
        }
        synchronized (SEEN) {
            if (!SEEN.add(type.getName())) {
                return;
            }
        }
        try {
            XposedBridge.hookAllMethods(type, "onTaskMovedToFront", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args == null) {
                        return;
                    }
                    for (int i = 0; i < param.args.length; i++) {
                        String pkg = pkgOf(param.args[i]);
                        if (pkg.length() > 0) {
                            moved = pkg;
                            movedAt = SystemClock.uptimeMillis();
                        }
                    }
                }
            });
        } catch (Throwable ignored) {
        }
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
            if (pkg.equals(waiting) && now - lastAt < 8000L) {
                return;
            }
            waiting = pkg;
            lastAt = now;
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
        try {
            Toast.makeText(ctx.getApplicationContext(), text, Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) {
        }
    }

    private static void ask(Context ctx, String kill, String open) {
        final String stop = kill == null ? "" : kill;
        final String start = open == null ? "" : open;
        final Context host = ctx;
        try {
            Intent intent = new Intent(VpnMask.ACTION);
            intent.setPackage("ru.nickstokes215.settings1plus");
            intent.putExtra("kill", stop);
            intent.putExtra("open", start);
            intent.addFlags(0x00000020);
            ctx.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                StringBuilder script = new StringBuilder();
                String safeStop = RootCmd.clean(stop);
                String safeOpen = RootCmd.clean(start);
                if (safeStop.length() > 0) {
                    script.append("am force-stop ").append(safeStop).append('\n');
                }
                if (safeOpen.length() > 0) {
                    script.append("am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p ")
                            .append(safeOpen).append('\n');
                }
                if (script.length() == 0) {
                    return;
                }
                script.append("exit\n");
                RootCmd.run(script.toString());
            }
        }, "s1p-vpn").start();
        if (host == null) {
            return;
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
