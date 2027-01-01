package ru.nickstokes215.settings1plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Сердцебиение хука и кнопка «Перезапустить» из шторки. */
public final class WatchdogReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null || intent.getAction() == null) {
            return;
        }
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        if (WatchdogControl.ACTION_RESTART.equals(intent.getAction())) {
            if (WatchdogControl.enabled(app)) {
                WatchdogControl.restartApp(app);
            }
            return;
        }
        if (!WatchdogControl.ACTION_BEAT.equals(intent.getAction())) {
            return;
        }
        boolean hook = intent.getBooleanExtra("hook_active", false);
        String status = intent.getStringExtra("status");
        int sockets = intent.getIntExtra("active_sockets", 0);
        String action = intent.getStringExtra("last_action_text");
        long stamp = intent.getLongExtra("timestamp", System.currentTimeMillis());
        if (status == null || status.length() == 0) {
            status = hook ? WatchdogControl.ST_ONLINE : WatchdogControl.ST_STOPPED;
        }
        WatchdogControl.writeStatus(app, status, "", "", Integer.toString(sockets),
                action == null ? "" : action, stamp);
    }
}
