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
    private static boolean missedCache;
    private static final ArrayList<Note> DRAW = new ArrayList<Note>();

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
                    PrefsBus.take(intent);
                    poke();
                } catch (Throwable ignored) {
                }
            }
        };
        try {
            IntentFilter filter = new IntentFilter(QsLabels.REFRESH);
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
            if (modeCal == 2) {
                // Вместо штатных часов: закрываем то, что прошивка уже нарисовала на этом холсте.
                PAINT.setStyle(Paint.Style.FILL);
                PAINT.setColor(Color.BLACK);
                canvas.drawRect(0, 0, w, h, PAINT);
            }
            hideStock(view, modeCal == 2 || modeNotes == 2);
            if (modeCal != 0) {
                calendar(view, canvas, modeCal == 1);
            }
            if (modeNotes != 0) {
                notes(view, canvas, modeNotes);
            }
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
        float top = overlay ? h * 0.40f : h * 0.08f;
        if (overlay) {
            PAINT.setStyle(Paint.Style.FILL);
            PAINT.setColor(0xCC000000);
            float pad = dp(view, 12);
            canvas.drawRoundRect(pad, top - dp(view, 8), w - pad, Math.min(h - dp(view, 8), top + dp(view, 280)),
                    dp(view, 16), dp(view, 16), PAINT);
        }
        Calendar now = Calendar.getInstance();
        PAINT.setStyle(Paint.Style.FILL);
        PAINT.setColor(Color.WHITE);
        PAINT.setTextAlign(Paint.Align.CENTER);
        PAINT.setFakeBoldText(true);
        PAINT.setTextSize(sp(view, overlay ? 40 : 64));
        String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        canvas.drawText(time, w / 2f, top + PAINT.getTextSize(), PAINT);
        PAINT.setFakeBoldText(false);
        PAINT.setTextSize(sp(view, 16));
        PAINT.setColor(0xFFE8E8E8);
        String month = new SimpleDateFormat("LLLL yyyy", new Locale("ru")).format(now.getTime());
        if (month.length() > 0) {
            month = month.substring(0, 1).toUpperCase(new Locale("ru")) + month.substring(1);
        }
        float monthY = top + PAINT.getTextSize() + sp(view, overlay ? 52 : 78);
        canvas.drawText(month, w / 2f, monthY, PAINT);
        String[] heads = {"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};
        float grid = Math.min(w * 0.92f, dp(view, 340));
        float cell = grid / 7f;
        float left = (w - grid) / 2f;
        float headY = monthY + dp(view, 22);
        PAINT.setTextSize(sp(view, 12));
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
        PAINT.setTextSize(sp(view, 14));
        for (int day = 1; day <= days; day++) {
            int index = lead + day - 1;
            int col = index % 7;
            int row = index / 7;
            float cx = left + cell * col + cell / 2f;
            float cy = headY + dp(view, 18) + row * (cell * 0.92f);
            if (day == today) {
                PAINT.setStyle(Paint.Style.STROKE);
                PAINT.setStrokeWidth(dp(view, 2));
                PAINT.setColor(0xFF3DA5FF);
                canvas.drawCircle(cx, cy - dp(view, 4), Math.min(cell, dp(view, 28)) * 0.38f, PAINT);
                PAINT.setStyle(Paint.Style.FILL);
                PAINT.setColor(Color.WHITE);
            } else {
                PAINT.setStyle(Paint.Style.FILL);
                PAINT.setColor(col >= 5 ? 0xFF9BB8DD : Color.WHITE);
            }
            canvas.drawText(Integer.toString(day), cx, cy, PAINT);
        }
    }

    private static void notes(View view, Canvas canvas, int mode) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - drawAt > 1500L) {
            drawAt = now;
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
        if (missedCache) {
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

    private static final class Note {
        String key;
        String pkg;
        String label;
        Icon icon;
        Bitmap bitmap;
        boolean missed;
    }
}
