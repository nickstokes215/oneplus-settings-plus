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
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.TypedValue;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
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
    private static int coverSec = -2;
    private static boolean nearNow;
    private static SensorEventListener coverListener;
    private static boolean coverLogged;

    private AodFace() {
    }

    public static void install(ClassLoader loader) {
        if (hooked) {
            return;
        }
        hooked = true;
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
            XposedBridge.hookAllMethods(View.class, "onDetachedFromWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    View view = (View) param.thisObject;
                    if (Boolean.TRUE.equals(view.getTag(HOST))) {
                        stopCover();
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
                        poke();
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: AOD слушатель " + t);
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
                syncCover(view);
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
                        broadcastMissed = !"0".equals(intent.getStringExtra("on"));
                        poke();
                        return;
                    }
                    PrefsBus.take(intent);
                    View host = best == null ? null : best.get();
                    if (host != null) {
                        syncCover(host);
                    }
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
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) {
            return;
        }
        Note note = new Note();
        note.key = sbn.getKey();
        note.pkg = sbn.getPackageName() == null ? "" : sbn.getPackageName();
        note.missed = missed(sbn);
        CharSequence title = n.extras == null ? null : n.extras.getCharSequence(Notification.EXTRA_TITLE);
        note.label = title == null ? note.pkg : title.toString();
        note.icon = n.getSmallIcon();
        NOTES.put(note.key, note);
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
        return blob.contains("пропущ") || blob.contains("missed");
    }

    private static void draw(View view, Canvas canvas) {
        if (view == null || canvas == null || !Boolean.TRUE.equals(view.getTag(HOST))) {
            return;
        }
        int modeCal = mode("aod_cal");
        int modeNotes = mode("aod_notes");
        boolean ring = "1".equals(flag("aod_miss", "0"));
        if (modeCal == 0 && modeNotes == 0 && !ring) {
            return;
        }
        int w = view.getWidth();
        int h = view.getHeight();
        if (w < 10 || h < 10) {
            return;
        }
        try {
            syncCover(view);
            scheduleBurn(view);
            if (ring || modeNotes != 0) {
                harvest(view.getContext());
            }
            if (modeCal == 2) {
                // Вместо штатных часов: закрываем холст до сдвига, чтобы края не светились.
                PAINT.setStyle(Paint.Style.FILL);
                PAINT.setColor(Color.BLACK);
                canvas.drawRect(0, 0, w, h, PAINT);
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
            if (ring && hasMissed()) {
                ring(view, canvas);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Прячем штатную полосу значков только в режиме «вместо», и только если класс так называется. */
    private static void hideStock(View view, boolean hide) {
        if (!(view instanceof ViewGroup)) {
            return;
        }
        walk((ViewGroup) view, hide);
    }

    private static void walk(ViewGroup group, boolean hide) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            String name = child.getClass().getName().toLowerCase(Locale.ROOT);
            boolean icon = name.contains("notification") || name.contains("notif") || name.contains("aodicon");
            if (icon && child.getHeight() > 0 && child.getHeight() < dp(child, 96)) {
                child.setAlpha(hide ? 0f : 1f);
            }
            if (child instanceof ViewGroup && !(child instanceof TextView)) {
                walk((ViewGroup) child, hide);
            }
        }
    }

    private static void calendar(View view, Canvas canvas, boolean overlay) {
        int w = view.getWidth();
        int h = view.getHeight();
        float scale = scaleOf();
        boolean timeOn = part("aod_part_time", "1");
        boolean weekOn = part("aod_part_week", "1");
        boolean dateOn = part("aod_part_date", "1");
        boolean gridOn = part("aod_part_grid", "1");
        boolean border = "1".equals(flag("aod_grid_border", "0"));
        String weight = flag("aod_day_weight", "normal");
        float dayMul = dayMul();
        int shift = shiftDp();
        String anchor = flag("aod_cal_anchor", "under");
        float grid = Math.min(w * 0.86f, dp(view, Math.round(220 * scale)));
        float cell = grid / 7f;
        float block = 0f;
        if (timeOn) {
            block += sp(view, Math.round(36 * scale)) + dp(view, 8);
        }
        if (weekOn) {
            block += sp(view, Math.round(14 * scale)) + dp(view, 6);
        }
        if (dateOn) {
            block += sp(view, Math.round(15 * scale)) + dp(view, 8);
        }
        if (gridOn) {
            block += dp(view, 18) + cell * 0.86f * 6f;
        }
        float top = anchorTop(view, anchor, shift, block, h);
        if (overlay) {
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
            PAINT.setTextSize(sp(view, Math.max(16, Math.round(36 * scale))));
            String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
            y += PAINT.getTextSize();
            canvas.drawText(time, w / 2f, y, PAINT);
            y += dp(view, 8);
        }
        PAINT.setFakeBoldText(false);
        if (weekOn) {
            PAINT.setColor(0xFFE8E8E8);
            PAINT.setTextSize(sp(view, Math.max(11, Math.round(14 * scale))));
            String weekday = new SimpleDateFormat("EEEE", new Locale("ru")).format(now.getTime());
            y += PAINT.getTextSize();
            canvas.drawText(weekday, w / 2f, y, PAINT);
            y += dp(view, 6);
        }
        if (dateOn) {
            PAINT.setColor(0xFFE8E8E8);
            PAINT.setTextSize(sp(view, Math.max(11, Math.round(15 * scale))));
            String month = new SimpleDateFormat("d MMMM yyyy", new Locale("ru")).format(now.getTime());
            y += PAINT.getTextSize();
            canvas.drawText(month, w / 2f, y, PAINT);
            y += dp(view, 8);
        }
        if (!gridOn) {
            return;
        }
        String[] heads = {"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};
        float left = (w - grid) / 2f;
        float headY = y + dp(view, 14);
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
            float cy = headY + dp(view, 16) + row * (cell * 0.86f);
            if (border) {
                PAINT.setStyle(Paint.Style.STROKE);
                PAINT.setStrokeWidth(Math.max(1f, dp(view, 1)));
                PAINT.setColor(0x55FFFFFF);
                float half = cell * 0.42f;
                canvas.drawRect(cx - half, cy - half, cx + half, cy - half + cell * 0.82f, PAINT);
            }
            if (day == today) {
                PAINT.setStyle(Paint.Style.STROKE);
                PAINT.setStrokeWidth(Math.max(1f, dp(view, 1)));
                PAINT.setColor(0xFF3DA5FF);
                canvas.drawCircle(cx, cy - daySp * 0.32f, Math.min(cell, dp(view, 22)) * 0.36f, PAINT);
                PAINT.setStyle(Paint.Style.FILL);
                PAINT.setColor(Color.WHITE);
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
            DRAW.addAll(NOTES.values());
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
        float y0 = mode == 2 ? view.getHeight() * 0.72f : view.getHeight() - band - dp(view, 28);
        if (mode == 1 && mode("aod_cal") == 1) {
            y0 = view.getHeight() - band - dp(view, 16);
        }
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
            Drawable drawable = note.icon.loadDrawable(ctx);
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

    private static boolean hasMissed() {
        if (missedCache || callMissed || broadcastMissed) {
            return true;
        }
        for (Note note : NOTES.values()) {
            if (note.missed) {
                return true;
            }
        }
        return false;
    }

    /**
     * Кольцо вокруг выреза. Внешний радиус не больше 18 dp и не вылезает
     * ниже верхней полосы 32 dp: это и есть «не доходит до статус-бара».
     */
    private static void ring(View view, Canvas canvas) {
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
            } else if (Build.VERSION.SDK_INT >= 29) {
                Display display = view.getDisplay();
                if (display != null && display.getCutout() != null
                        && !display.getCutout().getBoundingRects().isEmpty()) {
                    Rect pick = display.getCutout().getBoundingRects().get(0);
                    int[] loc = new int[2];
                    view.getLocationOnScreen(loc);
                    cx = pick.centerX() - loc[0];
                    cy = pick.centerY() - loc[1];
                    hole = Math.max(pick.width(), pick.height()) / 2f;
                }
            }
        } catch (Throwable ignored) {
        }
        float outer = hole + dp(view, 8);
        if (outer > dp(view, 18)) {
            outer = dp(view, 18);
        }
        float limit = dp(view, 32);
        if (cy > 0 && cy + outer > limit) {
            outer = Math.max(hole + dp(view, 3), limit - cy);
        }
        float thick = dp(view, 7);
        if (thick > outer * 0.45f) {
            thick = outer * 0.45f;
        }
        PAINT.setStyle(Paint.Style.STROKE);
        PAINT.setStrokeWidth(thick);
        PAINT.setColor(0xFF3DA5FF);
        canvas.drawCircle(cx, cy, Math.max(dp(view, 6), outer - thick / 2f), PAINT);
        PAINT.setStyle(Paint.Style.FILL);
    }

    private static int mode(String key) {
        String raw = flag(key, "0");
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

    private static float scaleOf() {
        try {
            int raw = Integer.parseInt(flag("aod_cal_scale", "60"));
            if (raw < 40) {
                raw = 40;
            }
            if (raw > 100) {
                raw = 100;
            }
            return raw / 100f;
        } catch (Throwable t) {
            return 0.6f;
        }
    }

    private static float dayMul() {
        String raw = flag("aod_day_size", "100");
        if ("80".equals(raw)) {
            return 0.8f;
        }
        if ("130".equals(raw)) {
            return 1.3f;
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
        if ("over".equals(anchor)) {
            top = dp(view, 40) + extra;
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
        float limit = h - Math.max(dp(view, 24), block * 0.25f);
        if (top > limit) {
            top = Math.max(dp(view, 28), limit);
        }
        if (top < dp(view, 8)) {
            top = dp(view, 8);
        }
        return top;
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
                host.postDelayed(this, 60000L);
            }
        };
        view.setTag(TICK, tick);
        view.postDelayed(tick, 60000L);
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
            Class<?> dep = Class.forName("com.android.systemui.Dependency");
            String[] types = {
                    "com.android.systemui.statusbar.notification.collection.NotifPipeline",
                    "com.android.systemui.statusbar.notification.collection.notifcollection.CommonNotifCollection"
            };
            Object pipe = null;
            for (int i = 0; i < types.length; i++) {
                try {
                    Class<?> clazz = Class.forName(types[i]);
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
            if (!callMissed) {
                broadcastMissed = false;
            }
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

    private static int coverSeconds() {
        String raw = flag("aod_cover", "stock");
        if ("1".equals(raw) || "2".equals(raw) || "3".equals(raw) || "4".equals(raw) || "5".equals(raw)) {
            return Integer.parseInt(raw);
        }
        return 0;
    }

    private static void syncCover(View view) {
        int want = coverSeconds();
        if (want == coverSec && (want == 0 || coverListener != null)) {
            if (want == 0) {
                view.setAlpha(1f);
            }
            return;
        }
        stopCover();
        coverSec = want;
        if (want == 0) {
            view.setAlpha(1f);
            return;
        }
        SensorManager manager = (SensorManager) view.getContext().getSystemService(Context.SENSOR_SERVICE);
        if (manager == null) {
            return;
        }
        Sensor sensor = manager.getDefaultSensor(Sensor.TYPE_PROXIMITY);
        if (sensor == null) {
            if (!coverLogged) {
                XposedBridge.log("SettingsPlus: датчика приближения нет, AOD сам не гаснет");
                coverLogged = true;
            }
            return;
        }
        final int delay = want;
        coverListener = new SensorEventListener() {
            @Override
            public void onSensorChanged(SensorEvent event) {
                boolean near = event.values != null && event.values.length > 0
                        && event.values[0] < event.sensor.getMaximumRange();
                nearNow = near;
                View host = best == null ? null : best.get();
                if (host == null) {
                    return;
                }
                if (!near) {
                    host.setAlpha(1f);
                    return;
                }
                host.postDelayed(() -> {
                    View later = best == null ? null : best.get();
                    if (later != null && nearNow && coverSec == delay) {
                        later.setAlpha(0f);
                    }
                }, delay * 1000L);
            }

            @Override
            public void onAccuracyChanged(Sensor sensor, int accuracy) {
            }
        };
        try {
            manager.registerListener(coverListener, sensor, SensorManager.SENSOR_DELAY_NORMAL);
        } catch (Throwable t) {
            if (!coverLogged) {
                XposedBridge.log("SettingsPlus: датчик приближения " + t);
                coverLogged = true;
            }
        }
    }

    private static void stopCover() {
        View host = best == null ? null : best.get();
        if (coverListener != null && host != null) {
            try {
                SensorManager manager = (SensorManager) host.getContext().getSystemService(Context.SENSOR_SERVICE);
                if (manager != null) {
                    manager.unregisterListener(coverListener);
                }
            } catch (Throwable ignored) {
            }
        }
        coverListener = null;
        nearNow = false;
        coverSec = -2;
    }

    private static final class Note {
        String key;
        String pkg;
        String label;
        Icon icon;
        Bitmap bitmap;
        boolean missed;
    }
}
