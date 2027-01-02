package ru.nickstokes215.settings1plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** После загрузки заново включает отмеченные пункты разработчика. Без root запись не из чего делать. */
public final class BootHold extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null || intent.getAction() == null) {
            return;
        }
        final Context app = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
        final PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                try {
                    Thread.sleep(8000L);
                } catch (InterruptedException ignored) {
                }
                DevHold.applyBoot(app);
                if ("1".equals(app.getSharedPreferences(TargetStore.PREF, Context.MODE_PRIVATE)
                        .getString(PlayProtect.KEY_HOLD, "0"))) {
                    PlayProtect.enforce(app, true);
                    Thread later = new Thread(() -> {
                        try {
                            Thread.sleep(60000L);
                        } catch (InterruptedException ignored) {
                        }
                        PlayProtect.enforce(app, false);
                    }, "play-boot");
                    later.setDaemon(true);
                    later.start();
                }
                if ("1".equals(app.getSharedPreferences(TargetStore.PREF, Context.MODE_PRIVATE)
                        .getString(RecentsClear.KEY, "0"))) {
                    RecentsClear.wipeFromApp(app);
                }
                WatchdogControl.apply(app);
            } finally {
                pending.finish();
            }
        }, "dev-hold").start();
    }
}
