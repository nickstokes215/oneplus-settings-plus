package ru.nickstokes215.settings1plus;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Одно тихое уведомление сторожа. Новое состояние перезаписывает старое, а не копится. */
public final class WatchdogNotes {

    public static final String CHANNEL = "s1p_watchdog";
    public static final String CHANNEL_QUIET = "s1p_watchdog_quiet";
    public static final int ID = 47021;

    private WatchdogNotes() {
    }

    public static void ensureChannel(Context ctx, boolean visible) {
        if (Build.VERSION.SDK_INT < 26 || ctx == null) {
            return;
        }
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        NotificationChannel shown = new NotificationChannel(
                CHANNEL, "Сетевой сторож", NotificationManager.IMPORTANCE_LOW);
        shown.setDescription("Статус зависших соединений выбранного приложения");
        shown.enableVibration(false);
        shown.setSound(null, null);
        shown.setShowBadge(false);
        nm.createNotificationChannel(shown);
        NotificationChannel quiet = new NotificationChannel(
                CHANNEL_QUIET, "Сетевой сторож, без шторки", NotificationManager.IMPORTANCE_MIN);
        quiet.setDescription("Служба Root без карточки в шторке");
        quiet.enableVibration(false);
        quiet.setSound(null, null);
        quiet.setShowBadge(false);
        nm.createNotificationChannel(quiet);
    }

    public static Notification build(Context ctx, String title, String text) {
        ensureChannel(ctx, WatchdogControl.showNote(ctx));
        Intent open = new Intent(ctx, SettingsActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent content = PendingIntent.getActivity(
                ctx, 71, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent restart = new Intent(WatchdogControl.ACTION_RESTART);
        restart.setPackage(ctx.getPackageName());
        PendingIntent action = PendingIntent.getBroadcast(
                ctx, 72, restart, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(ctx, WatchdogControl.showNote(ctx) ? CHANNEL : CHANNEL_QUIET)
                : new Notification.Builder(ctx);
        b.setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(true)
                .setContentIntent(content)
                .addAction(new Notification.Action.Builder(
                        null,
                        "Перезапустить",
                        action).build());
        if (Build.VERSION.SDK_INT >= 21) {
            b.setVisibility(WatchdogControl.showNote(ctx)
                    ? Notification.VISIBILITY_PUBLIC
                    : Notification.VISIBILITY_SECRET);
        }
        return b.build();
    }

    public static void show(Context ctx, String title, String text) {
        if (ctx == null) {
            return;
        }
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        if (!WatchdogControl.enabled(ctx)) {
            cancel(ctx);
            return;
        }
        nm.notify(ID, build(ctx, title, text));
    }

    public static void cancel(Context ctx) {
        if (ctx == null) {
            return;
        }
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.cancel(ID);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void buzz(Context ctx) {
        try {
            android.os.Vibrator v = (android.os.Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null) {
                return;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(android.os.VibrationEffect.createOneShot(40L, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                v.vibrate(40L);
            }
        } catch (Throwable ignored) {
        }
    }
}
