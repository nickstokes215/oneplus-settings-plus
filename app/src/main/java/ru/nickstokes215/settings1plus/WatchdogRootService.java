package ru.nickstokes215.settings1plus;

import android.app.Service;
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
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Резервный режим Root. Сам в код целевого приложения не входит.
 * Смотрит смену сети, экран и таймер, диагноз считает RootSocketMonitor.
 */
public final class WatchdogRootService extends Service {

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "watchdog-io");
        t.setDaemon(true);
        return t;
    });
    private ConnectivityManager.NetworkCallback networks;
    private BroadcastReceiver screen;
    private boolean screenOn = true;
    private boolean armed;
    private int lastTransport = -1;
    private boolean lastVpn;
    private String lastStatus = "";
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!alive()) {
                return;
            }
            if (!WatchdogControl.screenOnly(WatchdogRootService.this) || screenOn) {
                runCheck();
            }
            main.postDelayed(this, WatchdogControl.intervalSec(WatchdogRootService.this) * 1000L);
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Сразу, иначе система убьёт foreground-сервис за задержку.
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(WatchdogNotes.ID, WatchdogNotes.build(this, "Сетевой сторож", "Смотрю…"),
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(WatchdogNotes.ID, WatchdogNotes.build(this, "Сетевой сторож", "Смотрю…"));
            }
        } catch (Throwable ignored) {
        }
        String action = intent == null ? "" : intent.getAction();
        if (WatchdogControl.ACTION_STOP.equals(action) || !alive()) {
            halt();
            return START_NOT_STICKY;
        }
        arm();
        if (WatchdogControl.ACTION_CHECK.equals(action)) {
            main.removeCallbacks(tick);
            runCheck();
            main.postDelayed(tick, WatchdogControl.intervalSec(this) * 1000L);
        }
        return START_STICKY;
    }

    private boolean alive() {
        return WatchdogControl.enabled(this) && WatchdogControl.MODE_ROOT.equals(WatchdogControl.mode(this));
    }

    private void arm() {
        if (armed) {
            return;
        }
        armed = true;
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        screenOn = pm == null || pm.isInteractive();
        listenNetwork();
        listenScreen();
        main.removeCallbacks(tick);
        main.postDelayed(tick, 1500L);
    }

    private void listenNetwork() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm == null) {
                return;
            }
            networks = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    scheduleAfterChange(cm, network);
                }

                @Override
                public void onLost(Network network) {
                    main.postDelayed(() -> runCheck(), 3000L);
                }

                @Override
                public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                    scheduleAfterChange(cm, network);
                }
            };
            NetworkRequest req = new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build();
            cm.registerNetworkCallback(req, networks);
        } catch (Throwable ignored) {
        }
    }

    /** Внеплановая проверка через 3 секунды после смены транспорта или VPN. */
    private void scheduleAfterChange(ConnectivityManager cm, Network network) {
        try {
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
            boolean changed = transport != lastTransport || vpn != lastVpn;
            lastTransport = transport;
            lastVpn = vpn;
            if (changed) {
                main.postDelayed(this::runCheck, 3000L);
            }
        } catch (Throwable ignored) {
            main.postDelayed(this::runCheck, 3000L);
        }
    }

    private void listenScreen() {
        screen = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null || intent.getAction() == null) {
                    return;
                }
                if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                    screenOn = false;
                    if (WatchdogControl.screenOnly(WatchdogRootService.this)) {
                        main.removeCallbacks(tick);
                    }
                } else if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                    screenOn = true;
                    if (WatchdogControl.screenOnly(WatchdogRootService.this)) {
                        runCheck();
                        main.removeCallbacks(tick);
                        main.postDelayed(tick, WatchdogControl.intervalSec(WatchdogRootService.this) * 1000L);
                    }
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(screen, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(screen, filter);
            }
        } catch (Throwable ignored) {
        }
    }

    private void runCheck() {
        if (!alive()) {
            halt();
            return;
        }
        if (WatchdogControl.screenOnly(this) && !screenOn) {
            return;
        }
        io.execute(() -> {
            RootSocketMonitor.Snapshot snap;
            try {
                snap = RootSocketMonitor.check(WatchdogRootService.this);
            } catch (Throwable t) {
                snap = new RootSocketMonitor.Snapshot();
                snap.status = WatchdogControl.ST_IDLE;
                snap.action = "Проверка оборвалась";
            }
            final RootSocketMonitor.Snapshot done = snap;
            main.post(() -> publish(done));
        });
    }

    private void publish(RootSocketMonitor.Snapshot snap) {
        if (!alive()) {
            halt();
            return;
        }
        String prev = lastStatus;
        lastStatus = snap.status;
        WatchdogControl.writeStatus(this, snap.status,
                Integer.toString(snap.tcpLive),
                Integer.toString(snap.quic),
                "0",
                snap.action,
                0L);
        String title = titleOf(snap.status);
        String text = WatchdogControl.pkg(this) + " · TCP " + snap.tcpLive + " / QUIC " + snap.quic;
        if (WatchdogControl.ST_BROKEN.equals(snap.status) && !WatchdogControl.ST_BROKEN.equals(prev)) {
            WatchdogNotes.buzz(this);
        }
        if (WatchdogControl.showNote(this)) {
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    startForeground(WatchdogNotes.ID, WatchdogNotes.build(this, title, text),
                            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
                } else {
                    startForeground(WatchdogNotes.ID, WatchdogNotes.build(this, title, text));
                }
            } catch (Throwable ignored) {
                WatchdogNotes.show(this, title, text);
            }
        }
        maybeRestart(snap);
    }

    /**
     * Авто-перезапуск только при зависании, не при обрыве интернета.
     * Между попытками не меньше 120 секунд.
     */
    private void maybeRestart(RootSocketMonitor.Snapshot snap) {
        if (!WatchdogControl.autoRestart(this)) {
            WatchdogControl.setFails(this, 0);
            return;
        }
        if (WatchdogControl.ST_NET.equals(snap.status)) {
            return;
        }
        if (!WatchdogControl.ST_BROKEN.equals(snap.status)) {
            WatchdogControl.setFails(this, 0);
            return;
        }
        int fails = WatchdogControl.fails(this) + 1;
        WatchdogControl.setFails(this, fails);
        if (fails < WatchdogControl.threshold(this)) {
            return;
        }
        long last = WatchdogControl.lastRestart(this);
        if (System.currentTimeMillis() - last < WatchdogControl.RESTART_COOLDOWN_MS) {
            return;
        }
        WatchdogControl.markRestart(this);
        WatchdogControl.restartApp(this);
    }

    private static String titleOf(String status) {
        if (WatchdogControl.ST_ONLINE.equals(status)) {
            return "Онлайн";
        }
        if (WatchdogControl.ST_IDLE.equals(status)) {
            return "Спит в фоне";
        }
        if (WatchdogControl.ST_STOPPED.equals(status)) {
            return "Не запущен";
        }
        if (WatchdogControl.ST_NET.equals(status)) {
            return "Нет маршрута";
        }
        if (WatchdogControl.ST_BROKEN.equals(status)) {
            return "Отвалился";
        }
        return "Сетевой сторож";
    }

    private void halt() {
        main.removeCallbacks(tick);
        release();
        try {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } catch (Throwable ignored) {
        }
        WatchdogNotes.cancel(this);
        stopSelf();
    }

    private void release() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm != null && networks != null) {
                cm.unregisterNetworkCallback(networks);
            }
        } catch (Throwable ignored) {
        }
        networks = null;
        if (screen != null) {
            try {
                unregisterReceiver(screen);
            } catch (Throwable ignored) {
            }
            screen = null;
        }
        armed = false;
    }

    @Override
    public void onDestroy() {
        main.removeCallbacks(tick);
        release();
        io.shutdownNow();
        super.onDestroy();
    }
}
