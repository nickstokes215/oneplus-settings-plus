package ru.nickstokes215.settings1plus;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.lang.ref.WeakReference;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Режим LSPosed. Лечит сокеты внутри выбранного приложения и больше нигде.
 * Любая ошибка глотается: сторож не имеет права уронить чужой процесс.
 */
public final class NetworkWatchdogHook {

    private static final Map<Socket, Boolean> SOCKETS = new WeakHashMap<Socket, Boolean>();
    private static final Map<Socket, Boolean> STALE = new WeakHashMap<Socket, Boolean>();
    private static final Map<Object, Boolean> POOLS = new WeakHashMap<Object, Boolean>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static WeakReference<Application> appRef;
    private static boolean armed;
    private static boolean socketsHooked;
    private static int lastTransport = -1;
    private static boolean lastVpn;
    private static String flushWhy = "";
    private static final Runnable FLUSH = new Runnable() {
        @Override
        public void run() {
            try {
                flushNow(flushWhy);
            } catch (Throwable ignored) {
            }
        }
    };
    private static final Runnable BEAT = new Runnable() {
        @Override
        public void run() {
            try {
                if (active()) {
                    report(statusNow(), "Хук на месте", false);
                    MAIN.postDelayed(this, 15000L);
                }
            } catch (Throwable ignored) {
            }
        }
    };

    private NetworkWatchdogHook() {
    }

    public static void install(XC_LoadPackage.LoadPackageParam lp) {
        try {
            if (lp == null || lp.packageName == null) {
                return;
            }
            String target = pref(WatchdogControl.KEY_PKG, "ai.x.grok");
            if (!lp.packageName.equals(WatchdogControl.safePkg(target))) {
                return;
            }
            hookSockets(lp.classLoader);
            hookPools(lp.classLoader);
            hookAppCreate(lp.classLoader);
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: сторож не встал " + t.getClass().getSimpleName());
        }
    }

    private static void arm(Application app) {
        if (armed) {
            return;
        }
        armed = true;
        appRef = new WeakReference<Application>(app);
        listenNetwork(app);
        listenCommands(app);
        if (active()) {
            report(statusNow(), "Хук запущен", false);
            MAIN.postDelayed(BEAT, 15000L);
        }
    }

    /** Рефлексия: локальная заглушка короче, на телефоне метод есть у LSPosed. */
    private static void hookAppCreate(ClassLoader cl) {
        try {
            XC_MethodHook hook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (param.thisObject instanceof Application) {
                            arm((Application) param.thisObject);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            };
            Class<?> helpers = Class.forName("de.robv.android.xposed.XposedHelpers");
            java.lang.reflect.Method method = helpers.getMethod(
                    "findAndHookMethod", String.class, ClassLoader.class, String.class, Object[].class);
            method.invoke(null, "android.app.Application", cl, "onCreate", new Object[] {hook});
        } catch (Throwable ignored) {
        }
    }

    private static void hookAllCtors(Class<?> type, XC_MethodHook hook) {
        try {
            Class<?> bridge = Class.forName("de.robv.android.xposed.XposedBridge");
            java.lang.reflect.Method method = bridge.getMethod("hookAllConstructors", Class.class, XC_MethodHook.class);
            method.invoke(null, type, hook);
        } catch (Throwable ignored) {
        }
    }

    private static void hookSockets(ClassLoader cl) {
        if (socketsHooked) {
            return;
        }
        socketsHooked = true;
        hookCtor("java.net.Socket", cl);
        hookCtor("javax.net.ssl.SSLSocket", cl);
        hookCtor("com.android.org.conscrypt.ConscryptFileDescriptorSocket", cl);
        hookCtor("com.android.org.conscrypt.Java8FileDescriptorSocket", cl);
    }

    private static void hookCtor(String name, ClassLoader cl) {
        try {
            Class<?> type = XposedHelpers.findClass(name, cl);
            hookAllCtors(type, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (param.thisObject instanceof Socket) {
                            synchronized (SOCKETS) {
                                SOCKETS.put((Socket) param.thisObject, Boolean.TRUE);
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /** Слой Б необязателен. Нет OkHttp или имена сбиты — остаётся только закрытие сокетов. */
    private static void hookPools(ClassLoader cl) {
        try {
            Class<?> pool = XposedHelpers.findClass("okhttp3.ConnectionPool", cl);
            hookAllCtors(pool, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        synchronized (POOLS) {
                            POOLS.put(param.thisObject, Boolean.TRUE);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        try {
            Class<?> client = XposedHelpers.findClass("okhttp3.OkHttpClient", cl);
            hookAllCtors(client, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Object pool = XposedHelpers.getObjectField(param.thisObject, "connectionPool");
                        if (pool != null) {
                            synchronized (POOLS) {
                                POOLS.put(pool, Boolean.TRUE);
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void listenNetwork(Application app) {
        try {
            ConnectivityManager cm = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return;
            }
            ConnectivityManager.NetworkCallback cb = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    onNet(cm, network, "Сеть появилась");
                }

                @Override
                public void onLost(Network network) {
                    if (active()) {
                        markStale("Сеть пропала");
                    }
                }

                @Override
                public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                    onNet(cm, network, "Сменился транспорт");
                }
            };
            NetworkRequest req = new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build();
            cm.registerNetworkCallback(req, cb);
        } catch (Throwable ignored) {
        }
    }

    private static void onNet(ConnectivityManager cm, Network network, String why) {
        try {
            if (!active()) {
                return;
            }
            NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            int transport = -1;
            boolean vpn = false;
            if (caps != null) {
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    transport = NetworkCapabilities.TRANSPORT_WIFI;
                } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                    transport = NetworkCapabilities.TRANSPORT_CELLULAR;
                }
                vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
            }
            if (transport == lastTransport && vpn == lastVpn && lastTransport >= 0) {
                return;
            }
            lastTransport = transport;
            lastVpn = vpn;
            markStale(vpn ? "VPN переподключился" : why);
        } catch (Throwable ignored) {
        }
    }

    private static void listenCommands(Application app) {
        BroadcastReceiver recv = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                try {
                    if (intent == null) {
                        return;
                    }
                    if (WatchdogControl.ACTION_CFG.equals(intent.getAction())) {
                        if (active()) {
                            MAIN.removeCallbacks(BEAT);
                            report(statusNow(), "Настройки обновлены", false);
                            MAIN.postDelayed(BEAT, 15000L);
                        } else {
                            MAIN.removeCallbacks(BEAT);
                            MAIN.removeCallbacks(FLUSH);
                        }
                        return;
                    }
                    if (WatchdogControl.ACTION_CHECK.equals(intent.getAction())) {
                        if (active()) {
                            markStale("Проверка с экрана модуля");
                            MAIN.removeCallbacks(FLUSH);
                            flushNow("Проверка с экрана модуля");
                        } else {
                            report(WatchdogControl.ST_STOPPED, "Режим не LSPosed", false);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(WatchdogControl.ACTION_CFG);
        filter.addAction(WatchdogControl.ACTION_CHECK);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(recv, filter, Context.RECEIVER_EXPORTED);
            } else {
                app.registerReceiver(recv, filter);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Старые сокеты помечаются сейчас, закрываются через 2 секунды. Свежие, открытые после события, не трогаем. */
    private static void markStale(String why) {
        if (!active()) {
            return;
        }
        synchronized (SOCKETS) {
            STALE.putAll(SOCKETS);
        }
        flushWhy = why;
        MAIN.removeCallbacks(FLUSH);
        MAIN.postDelayed(FLUSH, 2000L);
    }

    private static void flushNow(String why) {
        if (!active()) {
            return;
        }
        int closed = 0;
        List<Socket> copy = new ArrayList<Socket>();
        synchronized (SOCKETS) {
            copy.addAll(STALE.keySet());
            STALE.clear();
        }
        for (int i = 0; i < copy.size(); i++) {
            Socket socket = copy.get(i);
            try {
                if (socket != null && !socket.isClosed()) {
                    socket.close();
                    closed++;
                }
            } catch (Throwable ignored) {
            }
        }
        int pools = 0;
        List<Object> poolCopy = new ArrayList<Object>();
        synchronized (POOLS) {
            poolCopy.addAll(POOLS.keySet());
        }
        for (int i = 0; i < poolCopy.size(); i++) {
            try {
                Object pool = poolCopy.get(i);
                if (pool != null) {
                    pool.getClass().getMethod("evictAll").invoke(pool);
                    pools++;
                }
            } catch (Throwable ignored) {
            }
        }
        String text = why + ", закрыто " + closed;
        if (pools > 0) {
            text = text + ", пулов " + pools;
        }
        report(statusNow(), text, true);
    }

    private static String statusNow() {
        int open = openCount();
        return open > 0 ? WatchdogControl.ST_ONLINE : WatchdogControl.ST_IDLE;
    }

    private static int openCount() {
        int n = 0;
        List<Socket> copy = new ArrayList<Socket>();
        synchronized (SOCKETS) {
            copy.addAll(SOCKETS.keySet());
        }
        for (int i = 0; i < copy.size(); i++) {
            Socket socket = copy.get(i);
            try {
                if (socket != null && !socket.isClosed()) {
                    n++;
                }
            } catch (Throwable ignored) {
            }
        }
        return n;
    }

    private static boolean active() {
        reload();
        return "1".equals(pref(WatchdogControl.KEY_ENABLED, "0"))
                && WatchdogControl.MODE_LSPOSED.equals(pref(WatchdogControl.KEY_MODE, WatchdogControl.MODE_LSPOSED));
    }

    private static void report(String status, String action, boolean afterReset) {
        Application app = appRef == null ? null : appRef.get();
        if (app == null) {
            return;
        }
        try {
            Intent beat = new Intent(WatchdogControl.ACTION_BEAT);
            beat.setPackage(WatchdogControl.MODULE);
            beat.putExtra("hook_active", active());
            beat.putExtra("status", status);
            beat.putExtra("active_sockets", openCount());
            beat.putExtra("last_action_text", afterReset ? action : action);
            beat.putExtra("timestamp", System.currentTimeMillis());
            app.sendBroadcast(beat);
        } catch (Throwable ignored) {
        }
    }

    private static Object xprefs;

    private static void reload() {
        try {
            Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
            if (xprefs == null) {
                xprefs = clazz.getConstructor(String.class, String.class)
                        .newInstance(WatchdogControl.MODULE, TargetStore.PREF);
            }
            try {
                clazz.getMethod("makeWorldReadable").invoke(xprefs);
            } catch (Throwable ignored) {
            }
            clazz.getMethod("reload").invoke(xprefs);
        } catch (Throwable ignored) {
            xprefs = null;
        }
    }

    private static String pref(String key, String fallback) {
        reload();
        try {
            if (xprefs == null) {
                return fallback;
            }
            Object value = xprefs.getClass().getMethod("getString", String.class, String.class)
                    .invoke(xprefs, key, fallback);
            if (value instanceof String && ((String) value).length() > 0) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }
}
