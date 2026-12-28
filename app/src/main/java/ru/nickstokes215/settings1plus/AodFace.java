package ru.nickstokes215.settings1plus;

import android.app.Notification;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.TypedValue;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Слой поверх AOD. Отдельной темы в списке Oxygen нет: прошивка свой список тем
 * наружу не отдаёт. Поэтому это дополнительный рисунок в уже открытом экране AOD.
 * Календарь и значки: 0 выкл, 1 поверх штатного, 2 вместо штатного.
 * Пропущенный: узкое голубое кольцо вокруг выреза, не на весь статус-бар.
 */
public final class AodFace {

    private static final int HOST = 0x51a71021;
    private static final int TICK = 0x51a71022;
    private static WeakReference<View> best;
    private static int bestArea;
    private static boolean hooked;
    private static boolean receiverOn;
    private static boolean seeded;
    private static final ConcurrentHashMap<String, Note> NOTES = new ConcurrentHashMap<String, Note>();
    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static Object xprefs;
    private static long xprefsAt;
    private static long drawAt;
    private static long harvestAt;
    private static boolean missedCache;
    private static boolean callMissed;
    private static boolean broadcastMissed;
    private static boolean pipeLogged;
    private static boolean callLogged;
    private static final ArrayList<Note> DRAW = new ArrayList<Note>();
    private static ClassLoader sysuiLoader;
    private static WeakReference<NotificationListenerService> listener;

    private AodFace() {
    }

    public static void install(ClassLoader loader) {
        if (hooked) {
            return;
        }
        hooked = true;
        sysuiLoader = loader;
        try {
            XposedBridge.hookAllMethods(View.class, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    consider((View) param.thisObject);
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: AOD attach " + t);
        }
        try {
            XposedBridge.hookAllMethods(ViewGroup.class, "dispatchDraw", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object canvas = param.args[0];
                    if (canvas instanceof Canvas) {
                        draw((View) param.thisObject, (Canvas) canvas);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: AOD draw " + t);
        }
        try {
            XposedBridge.hookAllMethods(android.widget.TextView.class, "setText", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (mode("aod_cal") != 3 || !(param.thisObject instanceof android.widget.TextView)) {
                        return;
                    }
                    android.widget.TextView tv = (android.widget.TextView) param.thisObject;
                    if (!clockText(tv.getText())) {
                        return;
                    }
                    tv.setTextColor(Color.TRANSPARENT);
                    tv.setAlpha(0f);
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: AOD часы " + t);
        }
        try {
            XposedBridge.hookAllMethods(View.class, "onDetachedFromWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    View view = (View) param.thisObject;
                    if (Boolean.TRUE.equals(view.getTag(HOST))) {
                        view.setTag(HOST, null);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        try {
            XposedBridge.hookAllMethods(NotificationListenerService.class, "onListenerConnected", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    seed((NotificationListenerService) param.thisObject);
                }
            });
            XposedBridge.hookAllMethods(NotificationListenerService.class, "onNotificationPosted", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!seeded && param.thisObject instanceof NotificationListenerService) {
                        seed((NotificationListenerService) param.thisObject);
                    }
                    if (param.args.length > 0 && param.args[0] instanceof StatusBarNotification) {
                        putNote((StatusBarNotification) param.args[0]);
                        poke();
                    }
                }
            });
            XposedBridge.hookAllMethods(NotificationListenerService.class, "onNotificationRemoved", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args.length > 0 && param.args[0] instanceof StatusBarNotification) {
                        NOTES.remove(((StatusBarNotification) param.args[0]).getKey());
                        syncRing();
                        poke();
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: AOD слушатель " + t);
        }
        hookConcrete(loader);
    }

    /** Конкретный слушатель Интерфейса. Базовый класс прошивка часто не вызывает. */
    private static void hookConcrete(ClassLoader loader) {
        String[] names = {
                "com.android.systemui.statusbar.NotificationListener",
                "com.android.systemui.statusbar.notification.NotificationListenerWithPlugins"
        };
        for (int i = 0; i < names.length; i++) {
            try {
                Class<?> clazz = Class.forName(names[i], false, loader);
                XposedBridge.hookAllMethods(clazz, "onListenerConnected", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof NotificationListenerService) {
                            listener = new WeakReference<NotificationListenerService>(
                                    (NotificationListenerService) param.thisObject);
                            seed((NotificationListenerService) param.thisObject);
                        }
                    }
                });
                XposedBridge.hookAllMethods(clazz, "onNotificationPosted", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof NotificationListenerService) {
                            listener = new WeakReference<NotificationListenerService>(
                                    (NotificationListenerService) param.thisObject);
                        }
                        if (param.args.length > 0 && param.args[0] instanceof StatusBarNotification) {
                            putNote((StatusBarNotification) param.args[0]);
                            poke();
                        }
                    }
                });
                XposedBridge.hookAllMethods(clazz, "onNotificationRemoved", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.args.length > 0 && param.args[0] instanceof StatusBarNotification) {
                            NOTES.remove(((StatusBarNotification) param.args[0]).getKey());
                            syncRing();
                            poke();
                        }
                    }
                });
                XposedBridge.log("SettingsPlus: слушатель уведомлений " + names[i]);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void consider(View view) {
        if (view == null) {
            return;
        }
        String name;
        try {
            name = view.getClass().getName().toLowerCase(Locale.ROOT);
        } catch (Throwable t) {
            return;
        }
        boolean named = name.contains("aod") || name.contains("doze") || name.contains("dream");
        if (!named) {
            return;
        }
        // Мелкие служебные виды (одна иконка, подпись) холстом не берём.
        view.post(() -> {
            try {
                int w = view.getWidth();
                int h = view.getHeight();
                int minW = dp(view, 160);
                int minH = dp(view, 120);
                if (w < minW || h < minH) {
                    return;
                }
                int area = w * h;
                View current = best == null ? null : best.get();
                if (current != null && current != view && area <= bestArea) {
                    return;
                }
                if (current != null && current != view) {
                    current.setTag(HOST, null);
                }
                best = new WeakReference<View>(view);
                bestArea = area;
                view.setTag(HOST, Boolean.TRUE);
                listen(view.getContext());
                XposedBridge.log("SettingsPlus: AOD холст " + view.getClass().getName()
                        + " " + w + "x" + h);
                view.invalidate();
            } catch (Throwable ignored) {
            }
        });
    }

    private static void listen(Context context) {
        if (receiverOn || context == null) {
            return;
        }
        final Context app = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                try {
                    if (intent != null && CallWatch.ACTION.equals(intent.getAction())) {
                        boolean on = !"0".equals(intent.getStringExtra("on"));
                        broadcastMissed = on;
                        // Снятие уведомления гасит кольцо сразу, не ждёт следующего опроса.
                        if (!on) {
                            dropMissedNotes();
                        }
                        syncRing();
                        poke();
                        return;
                    }
                    PrefsBus.take(intent);
                    poke();
                } catch (Throwable ignored) {
                }
            }
        };
        try {
            IntentFilter filter = new IntentFilter(QsLabels.REFRESH);
            filter.addAction(CallWatch.ACTION);
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                app.registerReceiver(receiver, filter);
            }
            receiverOn = true;
        } catch (Throwable ignored) {
        }
    }

    private static void poke() {
        View view = best == null ? null : best.get();
        if (view != null) {
            view.postInvalidate();
        }
    }

    private static void seed(NotificationListenerService service) {
        try {
            StatusBarNotification[] all = service.getActiveNotifications();
            NOTES.clear();
            if (all != null) {
                for (int i = 0; i < all.length; i++) {
                    putNote(all[i]);
                }
            }
            seeded = true;
            syncRing();
            poke();
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: AOD снимок уведомлений " + t);
        }
    }

    private static void putNote(StatusBarNotification sbn) {
        if (sbn == null || sbn.getNotification() == null) {
            return;
        }
        Notification n = sbn.getNotification();
        Note note = new Note();
        note.key = sbn.getKey();
        note.pkg = sbn.getPackageName() == null ? "" : sbn.getPackageName();
        note.missed = missed(sbn);
        note.sms = !note.missed && sms(sbn);
        note.summary = (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0;
        CharSequence title = n.extras == null ? null : n.extras.getCharSequence(Notification.EXTRA_TITLE);
        note.label = title == null ? note.pkg : title.toString();
        note.icon = n.getSmallIcon();
        NOTES.put(note.key, note);
        syncRing();
        if (NOTES.size() > 24) {
            String drop = null;
            for (String key : NOTES.keySet()) {
                drop = key;
                break;
            }
            if (drop != null) {
                NOTES.remove(drop);
            }
        }
    }

    private static boolean missed(StatusBarNotification sbn) {
        Notification n = sbn.getNotification();
        if (Notification.CATEGORY_MISSED_CALL.equals(n.category)) {
            return true;
        }
        String channel = n.getChannelId() == null ? "" : n.getChannelId().toLowerCase(Locale.ROOT);
        if (channel.contains("missed")) {
            return true;
        }
        String pkg = sbn.getPackageName() == null ? "" : sbn.getPackageName();
        boolean phone = pkg.contains("dialer") || pkg.contains("incall") || pkg.contains("telecom")
                || pkg.contains("contacts");
        if (!phone) {
            return false;
        }
        String blob = "";
        if (n.extras != null) {
            CharSequence title = n.extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence text = n.extras.getCharSequence(Notification.EXTRA_TEXT);
            blob = ((title == null ? "" : title) + " " + (text == null ? "" : text)).toLowerCase(Locale.ROOT);
        }
        if (n.tickerText != null) {
            blob = blob + " " + n.tickerText.toString().toLowerCase(Locale.ROOT);
        }
        if (blob.contains("пропущ") || blob.contains("missed")) {
            return true;
        }
        boolean ongoing = (n.flags & Notification.FLAG_ONGOING_EVENT) != 0
                || Notification.CATEGORY_CALL.equals(n.category);
        return phone && !ongoing;
    }

    private static boolean sms(StatusBarNotification sbn) {
        Notification n = sbn.getNotification();
        if (n == null) {
            return false;
        }
        if (Notification.CATEGORY_MISSED_CALL.equals(n.category) || Notification.CATEGORY_CALL.equals(n.category)) {
            return false;
        }
        if ((n.flags & Notification.FLAG_ONGOING_EVENT) != 0) {
            return false;
        }
        if (Notification.CATEGORY_MESSAGE.equals(n.category)) {
            return true;
        }
        String channel = n.getChannelId() == null ? "" : n.getChannelId().toLowerCase(Locale.ROOT);
        if (channel.contains("sms") || channel.contains("mms")) {
            return true;
        }
        String pkg = sbn.getPackageName() == null ? "" : sbn.getPackageName().toLowerCase(Locale.ROOT);
        return pkg.contains("mms") || pkg.contains("messaging") || pkg.contains(".messages");
    }

    private static boolean skipped(String pkg) {
        if (pkg == null || pkg.length() == 0) {
            return false;
        }
        String raw = flag("aod_note_skip", "");
        if (raw.length() == 0) {
            return false;
        }
        String[] parts = raw.split("[,;\\s]+");
        String low = pkg.toLowerCase(Locale.ROOT);
        for (int i = 0; i < parts.length; i++) {
            String piece = parts[i].trim().toLowerCase(Locale.ROOT);
            if (piece.length() > 0 && low.contains(piece)) {
                return true;
            }
        }
        return false;
    }

    private static String stamp(String pattern, String fallback) {
        String raw = pattern == null ? "" : pattern.trim();
        if (raw.length() == 0) {
            raw = fallback;
        }
        try {
            return new SimpleDateFormat(raw, new Locale("ru")).format(new Date());
        } catch (Throwable ignored) {
        }
        try {
            return new SimpleDateFormat(fallback, new Locale("ru")).format(new Date());
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static void draw(View view, Canvas canvas) {
        if (view == null || canvas == null || !Boolean.TRUE.equals(view.getTag(HOST))) {
            return;
        }
        int modeCal = mode("aod_cal");
        int modeNotes = mode("aod_notes");
        boolean ringOn = "1".equals(flag("aod_miss", "0"));
        boolean smsOn = "1".equals(flag("aod_sms", "0"));
        if (!ambient(view)) {
            undim();
            return;
        }
        if (modeCal == 0 && modeNotes == 0 && !ringOn && !smsOn) {
            undim();
            return;
        }
        int w = view.getWidth();
        int h = view.getHeight();
        if (w < 10 || h < 10) {
            return;
        }
        try {
            scheduleBurn(view);
            if (ringOn || smsOn || modeNotes != 0) {
                harvest(view.getContext());
            }
            if (modeCal == 2) {
                // Вместо всего: закрываем холст до сдвига, чтобы края не светились.
                PAINT.setStyle(Paint.Style.FILL);
                PAINT.setColor(Color.BLACK);
                canvas.drawRect(0, 0, w, h, PAINT);
            }
            if (modeCal == 3) {
                hideClock(view, true);
                float bandTop = clockTop(view);
                float bandBot = clockBottom(view);
                if (bandTop >= 0f && bandBot > bandTop) {
                    bandBot = bandBot + dp(view, 40);
                }
                if (bandTop >= 0f && bandBot > bandTop && bandBot - bandTop < h * 0.35f) {
                    // Полоса только по найденным часам и дате. Стикер выше или ниже не закрашивается.
                    PAINT.setStyle(Paint.Style.FILL);
                    PAINT.setColor(Color.BLACK);
                    canvas.drawRect(0, Math.max(0f, bandTop - dp(view, 4)), w, bandBot, PAINT);
                }
            } else {
                hideClock(view, false);
            }
            hideStock(view, modeCal == 2 || modeNotes == 2);
            canvas.save();
            float[] burn = burnShift(view);
            canvas.translate(burn[0], burn[1]);
            if (modeCal != 0) {
                calendar(view, canvas, modeCal == 1);
            }
            if (modeNotes != 0) {
                notes(view, canvas, modeNotes);
            }
            canvas.restore();
            rings(view, canvas, ringOn && hasMissed(), smsOn && hasSms());
        } catch (Throwable ignored) {
        }
    }

    /** Обычный включённый экран не холст. Короткий провал яркости не сбрасывает уже нарисованное. */
    private static long ambientAt;

    private static boolean ambient(View view) {
        if (view == null || !view.isShown()) {
            return false;
        }
        int state = -1;
        try {
            Display display = view.getDisplay();
            if (display != null) {
                state = display.getState();
            }
        } catch (Throwable ignored) {
        }
        boolean interactive = true;
        try {
            android.os.PowerManager pm = (android.os.PowerManager) view.getContext()
                    .getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                interactive = pm.isInteractive();
            }
        } catch (Throwable ignored) {
        }
        boolean locked = false;
        try {
            android.app.KeyguardManager km = (android.app.KeyguardManager) view.getContext()
                    .getSystemService(Context.KEYGUARD_SERVICE);
            locked = km != null && km.isKeyguardLocked();
        } catch (Throwable ignored) {
        }
        int bright = 255;
        try {
            bright = android.provider.Settings.System.getInt(
                    view.getContext().getContentResolver(),
                    android.provider.Settings.System.SCREEN_BRIGHTNESS, 255);
        } catch (Throwable ignored) {
        }
        boolean now = state == Display.STATE_DOZE || state == Display.STATE_DOZE_SUSPEND
                || state == Display.STATE_ON_SUSPEND || !interactive
                || (locked && bright <= 48);
        long up = android.os.SystemClock.uptimeMillis();
        if (now) {
            ambientAt = up;
            return true;
        }
        if (state == Display.STATE_OFF) {
            return false;
        }
        // AOD на Oxygen иногда на кадр выглядит включённым. Не гасим календарь из-за этого кадра.
        return locked && up - ambientAt < 2500L;
    }

    private static final int DIM_TAG = 0x51a71023;
    private static final ArrayList<WeakReference<View>> DIMMED = new ArrayList<WeakReference<View>>();

    private static void dim(View child) {
        if (child == null || child.getVisibility() != View.VISIBLE || child.getTag(DIM_TAG) != null) {
            return;
        }
        child.setTag(DIM_TAG, Integer.valueOf(View.VISIBLE));
        child.setAlpha(0f);
        child.setVisibility(View.INVISIBLE);
        DIMMED.add(new WeakReference<View>(child));
    }

    private static void show(View child) {
        if (child == null || child.getTag(DIM_TAG) == null) {
            return;
        }
        child.setTag(DIM_TAG, null);
        child.setAlpha(1f);
        if (child.getVisibility() != View.VISIBLE) {
            child.setVisibility(View.VISIBLE);
        }
    }

    private static void undim() {
        for (int i = 0; i < DIMMED.size(); i++) {
            show(DIMMED.get(i).get());
        }
        DIMMED.clear();
    }

    /** Штатные значки. «Вместо» прячет мелкие картинки и короткую полосу, где их большинство. */
    private static void hideStock(View view, boolean hide) {
        if (!(view instanceof ViewGroup)) {
            return;
        }
        walk((ViewGroup) view, hide);
    }

    private static void walk(ViewGroup group, boolean hide) {
        int icons = 0;
        int kids = group.getChildCount();
        for (int i = 0; i < kids; i++) {
            View child = group.getChildAt(i);
            String name = child.getClass().getName().toLowerCase(Locale.ROOT);
            String entry = "";
            try {
                if (child.getId() != View.NO_ID) {
                    entry = child.getResources().getResourceEntryName(child.getId()).toLowerCase(Locale.ROOT);
                }
            } catch (Throwable ignored) {
            }
            String blob = name + " " + entry;
            boolean named = blob.contains("notification") || blob.contains("notif") || blob.contains("aodicon")
                    || blob.contains("icon") || blob.contains("statusbar");
            boolean image = child instanceof ImageView;
            int cw = child.getWidth();
            int ch = child.getHeight();
            boolean small = (cw == 0 || cw < dp(child, 96)) && (ch == 0 || ch < dp(child, 96));
            if (!(child instanceof TextView) && small && (named || image)) {
                icons++;
                if (hide) {
                    dim(child);
                } else {
                    show(child);
                }
            }
            if (child instanceof ViewGroup && !(child instanceof TextView)) {
                walk((ViewGroup) child, hide);
            }
        }
        boolean strip = kids >= 2 && group.getHeight() > 0 && group.getHeight() < dp(group, 120);
        if (hide && strip && icons * 2 >= kids) {
            dim(group);
        } else if (!hide) {
            show(group);
        }
    }

    /** Прячет штатные часы и дату. Рисунок Bitmoji не трогает. */
    private static void hideClock(View view, boolean hide) {
        if (!(view instanceof ViewGroup)) {
            return;
        }
        boolean withBitmoji = "1".equals(flag("aod_bitmoji", "0"));
        walkClock((ViewGroup) view, hide, withBitmoji);
    }

    private static boolean clockLogged;

    private static void walkClock(ViewGroup group, boolean hide, boolean withBitmoji) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            String blob = viewBlob(child);
            boolean sticker = blob.contains("bitmoji") && !(child instanceof TextView);
            boolean timeText = child instanceof TextView && clockText(((TextView) child).getText());
            boolean named = blob.contains("clock") || blob.contains("time") || blob.contains("date")
                    || blob.contains("hour") || blob.contains("minute");
            if (sticker) {
                if (child instanceof ViewGroup) {
                    walkClock((ViewGroup) child, hide, withBitmoji);
                }
                continue;
            }
            if (child instanceof TextView && (timeText || named || (withBitmoji && shortLine((TextView) child)))) {
                paintClock(child, hide);
                continue;
            }
            boolean clockView = named && !blob.contains("notif") && !blob.contains("bitmoji");
            if (clockView && child instanceof ViewGroup && !containsSticker((ViewGroup) child)) {
                paintClock(child, hide);
                continue;
            }
            if (clockView && !(child instanceof ViewGroup)) {
                paintClock(child, hide);
                continue;
            }
            if (child instanceof ViewGroup && !(child instanceof TextView)) {
                walkClock((ViewGroup) child, hide, withBitmoji);
            }
        }
    }

    /** Короткая строка внутри блока Bitmoji: часы там часто без двоеточия в имени класса. */
    private static boolean shortLine(TextView view) {
        CharSequence raw = view.getText();
        if (raw == null) {
            return false;
        }
        String text = raw.toString().trim();
        if (text.length() < 1 || text.length() > 24) {
            return false;
        }
        if (text.contains("%") || text.toLowerCase(Locale.ROOT).contains("заряд")) {
            return false;
        }
        return text.matches(".*\\d.*") || clockText(text);
    }

    private static void paintClock(View child, boolean hide) {
        if (hide) {
            dim(child);
            if (!clockLogged) {
                clockLogged = true;
                XposedBridge.log("SettingsPlus: часы AOD спрятаны");
            }
        } else {
            show(child);
        }
    }

    private static boolean containsSticker(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            String blob = viewBlob(child);
            if (blob.contains("bitmoji") && !(child instanceof TextView)) {
                return true;
            }
            if (child instanceof ViewGroup && containsSticker((ViewGroup) child)) {
                return true;
            }
        }
        return false;
    }

    private static String viewBlob(View child) {
        String name = child.getClass().getName().toLowerCase(Locale.ROOT);
        String entry = "";
        try {
            if (child.getId() != View.NO_ID) {
                entry = child.getResources().getResourceEntryName(child.getId()).toLowerCase(Locale.ROOT);
            }
        } catch (Throwable ignored) {
        }
        return name + " " + entry;
    }

    /** Часы HH:mm или короткая дата. Длинный текст и процент батареи не трогаем. */
    private static boolean clockText(CharSequence raw) {
        if (raw == null) {
            return false;
        }
        String text = raw.toString().trim();
        if (text.length() < 3 || text.length() > 32) {
            return false;
        }
        if (text.matches("\\d{1,2}:\\d{2}(:\\d{2})?")) {
            return true;
        }
        String low = text.toLowerCase(Locale.ROOT);
        if (low.contains("%") || low.contains("заряд")) {
            return false;
        }
        return low.matches(".*\\d.*") && (low.contains("январ") || low.contains("феврал") || low.contains("март")
                || low.contains("апрел") || low.contains("мая") || low.contains("март") || low.contains("июн") || low.contains("июл")
                || low.contains("август") || low.contains("сентябр") || low.contains("октябр")
                || low.contains("ноябр") || low.contains("декабр") || low.contains("понедельник")
                || low.contains("вторник") || low.contains("сред") || low.contains("четверг")
                || low.contains("пятниц") || low.contains("суббот") || low.contains("воскресен"));
    }

    private static void calendar(View view, Canvas canvas, boolean overlay) {
        int w = view.getWidth();
        int h = view.getHeight();
        float timeScale = scalePct("aod_time_scale", 160);
        float dateScale = scalePct("aod_date_scale", 140);
        float weekScale = scalePct("aod_week_scale", 130);
        float scale = scaleOf();
        boolean timeOn = part("aod_part_time", "1");
        boolean weekOn = part("aod_part_week", "1");
        boolean dateOn = part("aod_part_date", "1");
        boolean gridOn = part("aod_part_grid", "1");
        boolean border = "1".equals(flag("aod_grid_border", "0"));
        boolean centerNum = "1".equals(flag("aod_num_center", "1"));
        String weight = flag("aod_day_weight", "normal");
        float dayMul = dayMul();
        int shift = shiftDp();
        String anchor = flag("aod_cal_anchor", "under");
        int inset = insetDp();
        float grid = Math.min(w - dp(view, inset * 2 + 8), dp(view, Math.round(220 * scale)));
        if (grid < dp(view, 120)) {
            grid = Math.min(w * 0.92f, dp(view, 160));
        }
        float cell = grid / 7f;
        float timeSize = sp(view, Math.max(18, Math.round(28 * timeScale)));
        float weekSize = sp(view, Math.max(12, Math.round(15 * weekScale)));
        float dateSize = sp(view, Math.max(12, Math.round(16 * dateScale)));
        float block = 0f;
        if (timeOn) {
            block += timeSize + dp(view, 8);
        }
        if (weekOn) {
            block += weekSize + dp(view, 6);
        }
        if (dateOn) {
            block += dateSize + dp(view, 8);
        }
        if (gridOn) {
            block += dp(view, 18) + cell * rowMul() * 6f;
        }
        float top = anchorTop(view, anchor, shift, block, h);
        if (overlay && "1".equals(flag("aod_plate", "0"))) {
            PAINT.setStyle(Paint.Style.FILL);
            PAINT.setColor(0xCC000000);
            float pad = dp(view, 10);
            canvas.drawRoundRect(pad, top - dp(view, 6), w - pad, Math.min(h - dp(view, 8), top + block + dp(view, 8)),
                    dp(view, 14), dp(view, 14), PAINT);
        }
        Calendar now = Calendar.getInstance();
        PAINT.setStyle(Paint.Style.FILL);
        PAINT.setTextAlign(Paint.Align.CENTER);
        float y = top;
        if (timeOn) {
            PAINT.setFakeBoldText(true);
            PAINT.setColor(Color.WHITE);
            PAINT.setTextSize(timeSize);
            String time = stamp(flag("aod_time_pat", "HH:mm"), "HH:mm");
            y += PAINT.getTextSize();
            canvas.drawText(time, w / 2f, y, PAINT);
            y += dp(view, 8);
        }
        PAINT.setFakeBoldText(false);
        if (weekOn) {
            PAINT.setColor(0xFFE8E8E8);
            PAINT.setTextSize(weekSize);
            String weekday = new SimpleDateFormat("EEEE", new Locale("ru")).format(now.getTime());
            y += PAINT.getTextSize();
            canvas.drawText(weekday, w / 2f, y, PAINT);
            y += dp(view, 6);
        }
        if (dateOn) {
            PAINT.setColor(0xFFE8E8E8);
            PAINT.setTextSize(dateSize);
            String month = stamp(flag("aod_date_pat", "d MMMM yyyy"), "d MMMM yyyy");
            y += PAINT.getTextSize();
            canvas.drawText(month, w / 2f, y, PAINT);
            y += dp(view, 8);
        }
        if (!gridOn) {
            return;
        }
        String[] heads = {"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};
        float left = (w - grid) / 2f;
        int lift = liftDp();
        float headY = y + dp(view, 14) - dp(view, lift);
        PAINT.setTextSize(sp(view, Math.max(9, Math.round(11 * scale))));
        PAINT.setFakeBoldText(false);
        for (int i = 0; i < 7; i++) {
            PAINT.setColor(i >= 5 ? 0xFF7EB6FF : 0xFFB0B0B0);
            canvas.drawText(heads[i], left + cell * i + cell / 2f, headY, PAINT);
        }
        Calendar cursor = (Calendar) now.clone();
        int today = cursor.get(Calendar.DAY_OF_MONTH);
        cursor.set(Calendar.DAY_OF_MONTH, 1);
        int dow = cursor.get(Calendar.DAY_OF_WEEK);
        int lead = (dow + 5) % 7;
        int days = cursor.getActualMaximum(Calendar.DAY_OF_MONTH);
        float daySp = sp(view, Math.max(9, Math.round(13 * scale * dayMul)));
        PAINT.setTextSize(daySp);
        boolean boldDays = "bold".equals(weight);
        boolean lightDays = "light".equals(weight);
        for (int day = 1; day <= days; day++) {
            int index = lead + day - 1;
            int col = index % 7;
            int row = index / 7;
            float cx = left + cell * col + cell / 2f;
            float cellH = cell * rowMul();
            float rowTop = headY + dp(view, 8) + row * cellH;
            float cy;
            float markY;
            if (centerNum) {
                float mid = rowTop + cellH * 0.5f;
                android.graphics.Paint.FontMetrics fm = PAINT.getFontMetrics();
                cy = mid - (fm.ascent + fm.descent) / 2f;
                markY = mid;
            } else {
                cy = rowTop + daySp * 0.8f;
                markY = cy - daySp * 0.32f;
            }
            if (border) {
                PAINT.setStyle(Paint.Style.STROKE);
                PAINT.setStrokeWidth(Math.max(1f, dp(view, 1)));
                PAINT.setColor(0x55FFFFFF);
                float half = cell * 0.42f;
                canvas.drawRect(cx - half, cy - half, cx + half, cy - half + cell * 0.82f, PAINT);
            }
            if (day == today && !"none".equals(flag("aod_today", "ring"))) {
                float r = Math.min(cell, dp(view, 22)) * 0.36f;
                if ("fill".equals(flag("aod_today", "ring"))) {
                    PAINT.setStyle(Paint.Style.FILL);
                    PAINT.setColor(0xFF3DA5FF);
                    canvas.drawCircle(cx, markY, r, PAINT);
                    PAINT.setColor(Color.BLACK);
                } else {
                    PAINT.setStyle(Paint.Style.STROKE);
                    PAINT.setStrokeWidth(Math.max(1f, dp(view, 1)));
                    PAINT.setColor(0xFF3DA5FF);
                    canvas.drawCircle(cx, markY, r, PAINT);
                    PAINT.setStyle(Paint.Style.FILL);
                    PAINT.setColor(Color.WHITE);
                }
            } else {
                PAINT.setStyle(Paint.Style.FILL);
                PAINT.setColor(col >= 5 ? 0xFF9BB8DD : Color.WHITE);
            }
            PAINT.setFakeBoldText(boldDays || day == today);
            if (lightDays && day != today) {
                PAINT.setFakeBoldText(false);
            }
            canvas.drawText(Integer.toString(day), cx, cy, PAINT);
        }
        PAINT.setFakeBoldText(false);
        PAINT.setStyle(Paint.Style.FILL);
    }

    private static void notes(View view, Canvas canvas, int mode) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - drawAt > 1500L) {
            drawAt = now;
            harvest(view.getContext());
            DRAW.clear();
            boolean childPkg = false;
            for (Note probe : NOTES.values()) {
                if (!probe.summary) {
                    childPkg = true;
                    break;
                }
            }
            for (Note probe : NOTES.values()) {
                if (probe.summary && childPkg && hasChild(probe.pkg)) {
                    continue;
                }
                if (skipped(probe.pkg)) {
                    continue;
                }
                DRAW.add(probe);
            }
            missedCache = false;
            for (int i = 0; i < DRAW.size(); i++) {
                if (DRAW.get(i).missed) {
                    missedCache = true;
                    break;
                }
            }
        }
        if (DRAW.isEmpty()) {
            return;
        }
        int count = Math.min(DRAW.size(), 18);
        int rowsPref = 0;
        try {
            rowsPref = Integer.parseInt(flag("aod_notes_rows", "3"));
        } catch (Throwable ignored) {
        }
        if (rowsPref != 2 && rowsPref != 3) {
            rowsPref = count > 10 ? 3 : 2;
        }
        int rows = Math.min(rowsPref, count);
        int per = (count + rows - 1) / rows;
        float gap = dp(view, 6);
        float avail = view.getWidth() - dp(view, 24);
        float size = Math.min(dp(view, 22), (avail - gap * (per - 1)) / per);
        if (size < dp(view, 12)) {
            size = dp(view, 12);
        }
        float band = rows * size + (rows - 1) * gap;
        String place = flag("aod_notes_at", "bottom");
        float y0;
        if ("clock".equals(place)) {
            y0 = clockBottom(view) + dp(view, 8);
            if (y0 < dp(view, 40)) {
                y0 = view.getHeight() * 0.42f;
            }
        } else if ("free".equals(place)) {
            y0 = dodge(view, view.getHeight() * 0.55f, band);
        } else {
            y0 = view.getHeight() - band - dp(view, 28);
        }
        y0 = dodge(view, y0, band);
        float rowW = per * size + (per - 1) * gap;
        float x0 = (view.getWidth() - rowW) / 2f;
        Context ctx = view.getContext();
        for (int i = 0; i < count; i++) {
            int col = i % per;
            int row = i / per;
            float x = x0 + col * (size + gap);
            float y = y0 + row * (size + gap);
            Note note = DRAW.get(i);
            Bitmap bitmap = icon(ctx, note, (int) size);
            if (bitmap != null) {
                canvas.drawBitmap(bitmap, x, y, PAINT);
            } else {
                PAINT.setStyle(Paint.Style.FILL);
                PAINT.setColor(0xFF3DA5FF);
                canvas.drawCircle(x + size / 2f, y + size / 2f, size / 2f, PAINT);
            }
        }
    }

    private static Bitmap icon(Context ctx, Note note, int size) {
        if (note.bitmap != null && !note.bitmap.isRecycled() && note.bitmap.getWidth() == size) {
            return note.bitmap;
        }
        if (ctx == null || note.icon == null) {
            return note.bitmap;
        }
        try {
            Context src = ctx;
            try {
                if (note.pkg != null && note.pkg.length() > 0) {
                    src = ctx.createPackageContext(note.pkg, Context.CONTEXT_IGNORE_SECURITY);
                }
            } catch (Throwable ignored) {
            }
            Drawable drawable = note.icon.loadDrawable(src);
            if (drawable == null) {
                return null;
            }
            Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bitmap);
            drawable.setBounds(0, 0, size, size);
            drawable.setTint(Color.WHITE);
            drawable.draw(c);
            note.bitmap = bitmap;
            return bitmap;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Кольцо только пока в статус-баре есть живое уведомление пропущенного. Журнал звонков кольцо не держит: запись остаётся и после просмотра. */
    private static boolean hasMissed() {
        for (Note note : NOTES.values()) {
            if (note.missed) {
                return true;
            }
        }
        if (seeded) {
            return false;
        }
        return broadcastMissed;
    }

    private static boolean hasSms() {
        for (Note note : NOTES.values()) {
            if (note.sms && !skipped(note.pkg)) {
                return true;
            }
        }
        return false;
    }

    private static void syncRing() {
        boolean live = false;
        for (Note note : NOTES.values()) {
            if (note.missed) {
                live = true;
                break;
            }
        }
        missedCache = live;
        if (live) {
            broadcastMissed = true;
            return;
        }
        if (seeded) {
            broadcastMissed = false;
            callMissed = false;
        }
    }

    private static void dropMissedNotes() {
        java.util.ArrayList<String> drop = new java.util.ArrayList<String>();
        for (java.util.Map.Entry<String, Note> entry : NOTES.entrySet()) {
            if (entry.getValue().missed) {
                drop.add(entry.getKey());
            }
        }
        for (int i = 0; i < drop.size(); i++) {
            NOTES.remove(drop.get(i));
        }
    }

    /**
     * Кольцо вокруг выреза. Одно уведомление — полный круг своего цвета.
     * Звонок и SMS вместе — две дуги. Диаметр и толщина в dp, сверху 48.
     */
    private static void rings(View view, Canvas canvas, boolean call, boolean sms) {
        if (!call && !sms) {
            return;
        }
        float cx = view.getWidth() / 2f;
        float cy = dp(view, 16);
        float hole = dp(view, 8);
        try {
            WindowInsets insets = view.getRootWindowInsets();
            DisplayCutout cut = insets == null ? null : insets.getDisplayCutout();
            if (cut != null && cut.getBoundingRects() != null && !cut.getBoundingRects().isEmpty()) {
                Rect pick = cut.getBoundingRects().get(0);
                for (int i = 1; i < cut.getBoundingRects().size(); i++) {
                    Rect next = cut.getBoundingRects().get(i);
                    if (next.top < pick.top) {
                        pick = next;
                    }
                }
                int[] loc = new int[2];
                view.getLocationInWindow(loc);
                cx = pick.centerX() - loc[0];
                cy = pick.centerY() - loc[1];
                hole = Math.max(pick.width(), pick.height()) / 2f;
            }
        } catch (Throwable ignored) {
        }
        float callOut = hole + dp(view, ringDp("aod_ring_out", 18));
        float smsOut = hole + dp(view, ringDp("aod_sms_out", 18));
        float callTh = dp(view, ringDp("aod_ring_th", 7));
        float smsTh = dp(view, ringDp("aod_sms_th", 7));
        float cap = dp(view, 48);
        if (callOut > cap) {
            callOut = cap;
        }
        if (smsOut > cap) {
            smsOut = cap;
        }
        PAINT.setStyle(Paint.Style.STROKE);
        PAINT.setAntiAlias(true);
        if (call && sms) {
            float outer = Math.max(callOut, smsOut);
            float thick = Math.max(callTh, smsTh);
            float r = Math.max(dp(view, 6), outer - thick / 2f);
            PAINT.setStrokeWidth(thick);
            PAINT.setColor(0xFF3DA5FF);
            canvas.drawArc(cx - r, cy - r, cx + r, cy + r, -90f, 180f, false, PAINT);
            PAINT.setColor(0xFF3DDB7A);
            canvas.drawArc(cx - r, cy - r, cx + r, cy + r, 90f, 180f, false, PAINT);
        } else if (call) {
            float r = Math.max(dp(view, 6), callOut - callTh / 2f);
            PAINT.setStrokeWidth(callTh);
            PAINT.setColor(0xFF3DA5FF);
            canvas.drawCircle(cx, cy, r, PAINT);
        } else {
            float r = Math.max(dp(view, 6), smsOut - smsTh / 2f);
            PAINT.setStrokeWidth(smsTh);
            PAINT.setColor(0xFF3DDB7A);
            canvas.drawCircle(cx, cy, r, PAINT);
        }
        PAINT.setStyle(Paint.Style.FILL);
    }

    private static int ringDp(String key, int fallback) {
        try {
            int raw = Integer.parseInt(flag(key, String.valueOf(fallback)));
            if (raw < 2) {
                return 2;
            }
            if (raw > 48) {
                return 48;
            }
            return raw;
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static int mode(String key) {
        String raw = flag(key, "0");
        if ("3".equals(raw)) {
            return 3;
        }
        if ("2".equals(raw)) {
            return 2;
        }
        if ("1".equals(raw)) {
            return 1;
        }
        return 0;
    }

    private static String flag(String key, String fallback) {
        String live = PrefsBus.peek(key);
        if (live != null && live.length() > 0) {
            return live;
        }
        try {
            long now = android.os.SystemClock.uptimeMillis();
            if (xprefs == null || now - xprefsAt > 800L) {
                xprefsAt = now;
                Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
                xprefs = clazz.getConstructor(String.class, String.class)
                        .newInstance("ru.nickstokes215.settings1plus", "targets");
                try {
                    clazz.getMethod("reload").invoke(xprefs);
                } catch (Throwable ignored) {
                }
            }
            Object value = xprefs.getClass().getMethod("getString", String.class, String.class)
                    .invoke(xprefs, key, null);
            if (value instanceof String && ((String) value).length() > 0) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private static int dp(View view, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, view.getResources().getDisplayMetrics()));
    }

    private static float sp(View view, int value) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, value, view.getResources().getDisplayMetrics());
    }

    private static float scalePct(String key, int fallback) {
        try {
            int raw = Integer.parseInt(flag(key, String.valueOf(fallback)));
            if (raw < 60) {
                raw = 60;
            }
            if (raw > 240) {
                raw = 240;
            }
            return raw / 100f;
        } catch (Throwable t) {
            return fallback / 100f;
        }
    }

    private static float scaleOf() {
        try {
            int raw = Integer.parseInt(flag("aod_cal_scale", "60"));
            if (raw < 40) {
                raw = 40;
            }
            if (raw > 200) {
                raw = 200;
            }
            return raw / 100f;
        } catch (Throwable t) {
            return 0.6f;
        }
    }

    private static float dayMul() {
        String raw = flag("aod_day_size", "100");
        if ("70".equals(raw)) {
            return 0.7f;
        }
        if ("80".equals(raw)) {
            return 0.8f;
        }
        if ("130".equals(raw)) {
            return 1.3f;
        }
        if ("160".equals(raw)) {
            return 1.6f;
        }
        return 1f;
    }

    private static int shiftDp() {
        try {
            int raw = Integer.parseInt(flag("aod_cal_shift", "0"));
            if (raw < 0) {
                return 0;
            }
            if (raw > 240) {
                return 240;
            }
            return raw;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static boolean part(String key, String fallback) {
        return "1".equals(flag(key, fallback));
    }

    private static float anchorTop(View view, String anchor, int shift, float block, int h) {
        float extra = dp(view, shift);
        float top;
        if (mode("aod_cal") == 3 || "slot".equals(anchor)) {
            float at = clockTop(view);
            if (at < 0f) {
                at = h * 0.16f;
            }
            top = at + extra;
        } else if ("over".equals(anchor)) {
            top = dp(view, 40) + extra;
        } else if ("texts".equals(anchor)) {
            top = textBottom(view);
            if (top <= 0f) {
                top = h * 0.55f;
            }
            top += dp(view, 8) + extra;
        } else if ("low".equals(anchor)) {
            top = view.getHeight() * 0.62f + extra;
            if (mode("aod_notes") != 0) {
                top = Math.max(top, notesBandBottom(view) + dp(view, 8) + extra);
            }
        } else {
            top = clockBottom(view);
            if (top <= 0f) {
                top = h * 0.36f;
            }
            top += dp(view, 10) + extra;
        }
        if ("1".equals(flag("aod_dodge", "1"))) {
            top = dodge(view, top, block);
        }
        float limit = h - Math.max(dp(view, 24), block * 0.25f);
        if (top > limit) {
            top = Math.max(dp(view, 28), limit);
        }
        if (top < dp(view, 8)) {
            top = dp(view, 8);
        }
        return top;
    }

    private static float clockTop(View view) {
        if (!(view instanceof ViewGroup)) {
            return 0f;
        }
        float[] best = new float[] {-1f};
        walkTop((ViewGroup) view, best);
        return best[0];
    }

    private static void walkTop(ViewGroup group, float[] best) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof TextView && clockText(((TextView) child).getText())) {
                int[] loc = new int[2];
                child.getLocationInWindow(loc);
                View tagged = child;
                while (tagged != null && !Boolean.TRUE.equals(tagged.getTag(HOST))) {
                    tagged = tagged.getParent() instanceof View ? (View) tagged.getParent() : null;
                }
                if (tagged != null) {
                    int[] host = new int[2];
                    tagged.getLocationInWindow(host);
                    float top = loc[1] - host[1];
                    if (top >= 0f && top < tagged.getHeight() * 0.75f && (best[0] < 0f || top < best[0])) {
                        best[0] = top;
                    }
                }
            } else if (child instanceof ViewGroup && !(child instanceof TextView)) {
                walkTop((ViewGroup) child, best);
            }
        }
    }

    private static float textBottom(View view) {
        if (!(view instanceof ViewGroup)) {
            return 0f;
        }
        float[] best = new float[] {0f};
        walkText((ViewGroup) view, best);
        return best[0];
    }

    private static void walkText(ViewGroup group, float[] best) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof TextView && child.getVisibility() == View.VISIBLE && child.getAlpha() > 0.05f) {
                CharSequence text = ((TextView) child).getText();
                if (text != null && text.toString().trim().length() > 0) {
                    int[] loc = new int[2];
                    child.getLocationInWindow(loc);
                    View tagged = child;
                    while (tagged != null && !Boolean.TRUE.equals(tagged.getTag(HOST))) {
                        tagged = tagged.getParent() instanceof View ? (View) tagged.getParent() : null;
                    }
                    if (tagged != null) {
                        int[] host = new int[2];
                        tagged.getLocationInWindow(host);
                        float bottom = loc[1] - host[1] + child.getHeight();
                        if (bottom > best[0] && bottom < tagged.getHeight() * 0.92f) {
                            best[0] = bottom;
                        }
                    }
                }
            } else if (child instanceof ViewGroup && !(child instanceof TextView)) {
                walkText((ViewGroup) child, best);
            }
        }
    }

    private static float clockBottom(View view) {
        if (!(view instanceof ViewGroup)) {
            return 0f;
        }
        float[] bestY = new float[] {0f};
        walkClock((ViewGroup) view, bestY);
        return bestY[0];
    }

    private static void walkClock(ViewGroup group, float[] bestY) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof TextView) {
                CharSequence text = ((TextView) child).getText();
                if (text != null && text.toString().matches("\\d{1,2}:\\d{2}")) {
                    int[] loc = new int[2];
                    child.getLocationInWindow(loc);
                    int[] host = new int[2];
                    View root = group.getRootView();
                    // Координата относительно холста AOD, не всего окна.
                    View tagged = child;
                    while (tagged != null && !Boolean.TRUE.equals(tagged.getTag(HOST))) {
                        tagged = tagged.getParent() instanceof View ? (View) tagged.getParent() : null;
                    }
                    if (tagged != null) {
                        tagged.getLocationInWindow(host);
                        float bottom = loc[1] - host[1] + child.getHeight();
                        if (bottom > bestY[0] && bottom < tagged.getHeight() * 0.7f) {
                            bestY[0] = bottom;
                        }
                    }
                }
            } else if (child instanceof ViewGroup && !(child instanceof TextView)) {
                walkClock((ViewGroup) child, bestY);
            }
        }
    }

    private static float notesBandBottom(View view) {
        int count = Math.min(Math.max(NOTES.size(), 1), 18);
        int rowsPref = 3;
        try {
            rowsPref = Integer.parseInt(flag("aod_notes_rows", "3"));
        } catch (Throwable ignored) {
        }
        if (rowsPref != 2 && rowsPref != 3) {
            rowsPref = 3;
        }
        int rows = Math.min(rowsPref, count);
        float size = dp(view, 18);
        float gap = dp(view, 6);
        float y0 = view.getHeight() * 0.72f;
        return y0 + rows * size + (rows - 1) * gap;
    }

    private static float[] burnShift(View view) {
        int phase = (int) ((System.currentTimeMillis() / 60000L) % 9L);
        int col = phase % 3;
        int row = phase / 3;
        float step = dp(view, 3);
        return new float[] {(col - 1) * step, (row - 1) * step};
    }

    private static void scheduleBurn(View view) {
        if (view.getTag(TICK) != null) {
            return;
        }
        Runnable tick = new Runnable() {
            @Override
            public void run() {
                View host = best == null ? null : best.get();
                if (host == null) {
                    return;
                }
                host.invalidate();
                String pattern = flag("aod_time_pat", "HH:mm");
                boolean seconds = pattern.indexOf('s') >= 0 || pattern.indexOf('S') >= 0;
                // Реже минуты: иначе календарь пропадает до следующего тика, если один кадр решили что экран включён.
                host.postDelayed(this, seconds && mode("aod_cal") != 0 ? 1000L : 3000L);
            }
        };
        view.setTag(TICK, tick);
        view.postDelayed(tick, 3000L);
    }

    private static void harvest(Context ctx) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - harvestAt < 2000L) {
            return;
        }
        harvestAt = now;
        if (!pullPipeline()) {
            // Очередь не прочиталась: уже собранные значки не выбрасываем.
        }
        refreshCalls(ctx);
    }

    private static boolean pullPipeline() {
        try {
            ClassLoader loader = sysuiLoader;
            if (loader == null) {
                View host = best == null ? null : best.get();
                loader = host == null ? AodFace.class.getClassLoader() : host.getContext().getClassLoader();
            }
            NotificationListenerService live = listener == null ? null : listener.get();
            if (live != null) {
                try {
                    StatusBarNotification[] active = live.getActiveNotifications();
                    if (active != null) {
                        NOTES.clear();
                        for (int i = 0; i < active.length; i++) {
                            putNote(active[i]);
                        }
                        seeded = true;
                        syncRing();
                        if (!pipeLogged) {
                            XposedBridge.log("SettingsPlus: уведомлений у слушателя " + active.length);
                            pipeLogged = true;
                        }
                        return true;
                    }
                } catch (Throwable ignored) {
                }
            }
            Class<?> dep = Class.forName("com.android.systemui.Dependency", false, loader);
            String[] types = {
                    "com.android.systemui.statusbar.notification.collection.NotifPipeline",
                    "com.android.systemui.statusbar.notification.collection.notifcollection.CommonNotifCollection"
            };
            Object pipe = null;
            for (int i = 0; i < types.length; i++) {
                try {
                    Class<?> clazz = Class.forName(types[i], false, loader);
                    pipe = dep.getMethod("get", Class.class).invoke(null, clazz);
                    if (pipe != null) {
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (pipe == null) {
                if (!pipeLogged) {
                    XposedBridge.log("SettingsPlus: очередь уведомлений не найдена");
                    pipeLogged = true;
                }
                return false;
            }
            Object list = null;
            String[] methods = {"getAllNotifs", "getAllNotifications"};
            for (int i = 0; i < methods.length; i++) {
                try {
                    list = pipe.getClass().getMethod(methods[i]).invoke(pipe);
                    if (list != null) {
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (!(list instanceof java.util.Collection)) {
                if (!pipeLogged) {
                    XposedBridge.log("SettingsPlus: очередь без списка " + pipe.getClass().getName());
                    pipeLogged = true;
                }
                return false;
            }
            ArrayList<StatusBarNotification> found = new ArrayList<StatusBarNotification>();
            for (Object entry : (java.util.Collection<?>) list) {
                StatusBarNotification sbn = sbnOf(entry);
                if (sbn != null) {
                    found.add(sbn);
                }
            }
            NOTES.clear();
            for (int i = 0; i < found.size(); i++) {
                putNote(found.get(i));
            }
            seeded = true;
            syncRing();
            if (!pipeLogged) {
                XposedBridge.log("SettingsPlus: уведомлений в очереди " + found.size());
                pipeLogged = true;
            }
            return true;
        } catch (Throwable t) {
            if (!pipeLogged) {
                XposedBridge.log("SettingsPlus: очередь уведомлений " + t);
                pipeLogged = true;
            }
            return false;
        }
    }

    private static StatusBarNotification sbnOf(Object entry) {
        if (entry instanceof StatusBarNotification) {
            return (StatusBarNotification) entry;
        }
        if (entry == null) {
            return null;
        }
        String[] methods = {"getSbn", "getStatusBarNotification"};
        for (int i = 0; i < methods.length; i++) {
            try {
                Object value = entry.getClass().getMethod(methods[i]).invoke(entry);
                if (value instanceof StatusBarNotification) {
                    return (StatusBarNotification) value;
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            java.lang.reflect.Field field = entry.getClass().getDeclaredField("mSbn");
            field.setAccessible(true);
            Object value = field.get(entry);
            if (value instanceof StatusBarNotification) {
                return (StatusBarNotification) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void refreshCalls(Context ctx) {
        if (ctx == null) {
            return;
        }
        try {
            android.database.Cursor cursor = ctx.getContentResolver().query(
                    android.provider.CallLog.Calls.CONTENT_URI,
                    new String[] {"_id"},
                    "type=3 AND new=1",
                    null,
                    null);
            if (cursor == null) {
                return;
            }
            callMissed = cursor.getCount() > 0;
            cursor.close();
            if (!callLogged) {
                XposedBridge.log("SettingsPlus: журнал пропущенных " + (callMissed ? "есть" : "пусто"));
                callLogged = true;
            }
        } catch (Throwable t) {
            if (!callLogged) {
                XposedBridge.log("SettingsPlus: журнал звонков недоступен " + t.getClass().getSimpleName());
                callLogged = true;
            }
        }
    }

    private static final class Note {
        String key;
        String pkg;
        String label;
        Icon icon;
        Bitmap bitmap;
        boolean missed;
        boolean sms;
        boolean summary;
    }

    private static boolean hasChild(String pkg) {
        if (pkg == null) {
            return false;
        }
        for (Note note : NOTES.values()) {
            if (!note.summary && pkg.equals(note.pkg)) {
                return true;
            }
        }
        return false;
    }

    private static int liftDp() {
        try {
            int raw = Integer.parseInt(flag("aod_week_lift", "6"));
            if (raw < 0) {
                return 0;
            }
            if (raw > 24) {
                return 24;
            }
            return raw;
        } catch (Throwable t) {
            return 6;
        }
    }

    private static int insetDp() {
        try {
            int raw = Integer.parseInt(flag("aod_cal_inset", "0"));
            if (raw < 0) {
                return 0;
            }
            if (raw > 64) {
                return 64;
            }
            return raw;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static float rowMul() {
        String raw = flag("aod_row_gap", "86");
        if ("70".equals(raw)) {
            return 0.70f;
        }
        if ("100".equals(raw)) {
            return 1.00f;
        }
        if ("120".equals(raw)) {
            return 1.20f;
        }
        return 0.86f;
    }

    /** Опускает блок под уже занятые виды: часы, погоду чужого модуля, значки. */
    private static float dodge(View host, float top, float block) {
        ArrayList<float[]> bands = new ArrayList<float[]>();
        collectBands(host, host, bands, 0);
        float gap = dp(host, 8);
        for (int n = 0; n < 16; n++) {
            boolean hit = false;
            for (int i = 0; i < bands.size(); i++) {
                float a = bands.get(i)[0];
                float b = bands.get(i)[1];
                if (top < b && top + block > a) {
                    top = b + gap;
                    hit = true;
                }
            }
            if (!hit) {
                break;
            }
        }
        return top;
    }

    private static void collectBands(View view, View host, ArrayList<float[]> bands, int depth) {
        if (view == null || depth > 10 || view.getVisibility() != View.VISIBLE || view.getAlpha() < 0.05f) {
            return;
        }
        boolean leaf = view instanceof TextView || view instanceof ImageView
                || !(view instanceof ViewGroup) || ((ViewGroup) view).getChildCount() == 0;
        String name = "";
        try {
            name = view.getClass().getName().toLowerCase(Locale.ROOT);
        } catch (Throwable ignored) {
        }
        boolean foreign = name.contains("weather") || name.contains("customizer") || name.contains("oxygen");
        if (view != host && (leaf || foreign) && view.getWidth() > dp(host, 20) && view.getHeight() > dp(host, 8)) {
            int[] loc = new int[2];
            int[] base = new int[2];
            view.getLocationInWindow(loc);
            host.getLocationInWindow(base);
            float y = loc[1] - base[1];
            float bottom = y + view.getHeight();
            if (bottom > 0 && y < host.getHeight()) {
                bands.add(new float[] {y, bottom});
            }
        }
        if (view instanceof ViewGroup && !(view instanceof TextView)) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectBands(group.getChildAt(i), host, bands, depth + 1);
            }
        }
    }
}
