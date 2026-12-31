package ru.nickstokes215.settings1plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Build;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Проценты на шкалах яркости и громкости. Рисуются в onDraw, дерево SystemUI не меняется.
 * OxygenOS рисует ползунок своим видом, не обязательно наследником AbsSeekBar.
 */
public final class SliderPercent {

    private static final int TAG_KIND = 0x51a71003;
    private static final int KIND_NO = 3;
    private static final int KIND_BRIGHT = 1;
    private static final int KIND_VOL = 2;
    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final ArrayList<WeakReference<View>> SEEN = new ArrayList<WeakReference<View>>();
    private static final HashMap<String, Integer> CLASS_KIND = new HashMap<String, Integer>();
    private static boolean receiverOn;
    private static boolean loggedBright;
    private static boolean loggedVol;
    private static boolean loggedMiss;
    private static long prefsAt;
    private static String prefsXml = "";
    private static Object xprefs;
    private static boolean xprefsTried;
    private static long xprefsAt;

    private SliderPercent() {
    }

    public static void install(ClassLoader loader) {
        hookDraw(loader, "android.widget.ProgressBar", "onDraw");
        hookDraw(loader, "android.widget.AbsSeekBar", "onDraw");
        hookDraw(loader, "android.widget.SeekBar", "onDraw");
        String[] extra = {
                "com.coui.appcompat.seekbar.COUISeekBar",
                "com.coui.appcompat.seekbar.COUIVerticalSeekBar",
                "com.oplus.appcompat.seekbar.OplusSeekBar",
                "com.android.systemui.settings.brightness.ToggleSeekBar",
                "com.android.systemui.settings.brightness.BrightnessSliderView",
                "com.oplus.systemui.qs.brightness.OplusBrightnessSliderView",
                "com.oplus.systemui.qs.widget.OplusToggleSliderView",
                "com.oplus.systemui.volume.OplusVolumeSeekBar",
                "com.oplus.systemui.volume.VolumeSeekBar"
        };
        for (int i = 0; i < extra.length; i++) {
            hookDraw(loader, extra[i], "onDraw");
            hookDraw(loader, extra[i], "dispatchDraw");
        }
        // Общий dispatchDraw только как калитка: чужой вид выходит по классу, без обхода дерева.
        hookSeekDraw(loader);
        XposedBridge.log("SettingsPlus: проценты шкал слушаются");
        hookTouch(loader);
    }

    private static final java.util.IdentityHashMap<Class<?>, Boolean> SEEK_DRAW =
            new java.util.IdentityHashMap<Class<?>, Boolean>();

    /** Рисуем только поверх шкалы. Остальные виды шторки не разбираются. */
    private static void hookSeekDraw(ClassLoader loader) {
        try {
            Class<?> viewClass = XposedHelpers.findClass("android.view.View", loader);
            XposedBridge.hookAllMethods(viewClass, "dispatchDraw", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof View)) {
                            return;
                        }
                        View view = (View) param.thisObject;
                        if (!seekDraw(view.getClass())) {
                            return;
                        }
                        Canvas canvas = null;
                        if (param.args != null) {
                            for (int i = 0; i < param.args.length; i++) {
                                if (param.args[i] instanceof Canvas) {
                                    canvas = (Canvas) param.args[i];
                                    break;
                                }
                            }
                        }
                        draw(view, canvas);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static boolean seekDraw(Class<?> type) {
        Boolean known = SEEK_DRAW.get(type);
        if (known != null) {
            return known.booleanValue();
        }
        String name = type.getName().toLowerCase(Locale.ROOT);
        boolean yes = name.contains("seek") || name.contains("slider") || name.contains("bright")
                || name.contains("volume");
        if (SEEK_DRAW.size() < 2000) {
            SEEK_DRAW.put(type, Boolean.valueOf(yes));
        }
        return yes;
    }

    private static void hookTouch(ClassLoader loader) {
        try {
            Class<?> viewClass = XposedHelpers.findClass("android.view.View", loader);
            XposedBridge.hookAllMethods(viewClass, "onTouchEvent", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof View) || param.args == null || param.args.length == 0) {
                            return;
                        }
                        if (!(param.args[0] instanceof android.view.MotionEvent)) {
                            return;
                        }
                        View view = (View) param.thisObject;
                        String name = view.getClass().getName().toLowerCase(Locale.ROOT);
                        if (!(name.contains("seek") || name.contains("slider") || name.contains("brightness") || name.contains("volume"))) {
                            return;
                        }
                        int action = ((android.view.MotionEvent) param.args[0]).getActionMasked();
                        if (action == android.view.MotionEvent.ACTION_DOWN || action == android.view.MotionEvent.ACTION_MOVE) {
                            rememberTouch(view);
                        } else if (action == android.view.MotionEvent.ACTION_UP || action == android.view.MotionEvent.ACTION_CANCEL) {
                            forgetTouch(view);
                            view.postInvalidateOnAnimation();
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void hookDraw(ClassLoader loader, String className, String method) {
        try {
            Class<?> clazz = XposedHelpers.findClass(className, loader);
            XposedBridge.hookAllMethods(clazz, method, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof View)) {
                            return;
                        }
                        Canvas canvas = null;
                        if (param.args != null) {
                            for (int i = 0; i < param.args.length; i++) {
                                if (param.args[i] instanceof Canvas) {
                                    canvas = (Canvas) param.args[i];
                                    break;
                                }
                            }
                        }
                        draw((View) param.thisObject, canvas);
                    } catch (Throwable t) {
                        XposedBridge.log("SettingsPlus: процент шкалы не нарисован");
                        XposedBridge.log(t);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void draw(View view, Canvas canvas) {
        if (view == null || canvas == null) {
            return;
        }
        if (Looper.myLooper() != Looper.getMainLooper()) {
            return;
        }
        if (!sliderClass(view)) {
            return;
        }
        int kind = kindOf(view);
        if (kind != KIND_BRIGHT && kind != KIND_VOL) {
            return;
        }
        if (!enabled(kind)) {
            return;
        }
        if (dragOnly() && !dragging(view)) {
            return;
        }
        float width = view.getWidth() - view.getPaddingLeft() - view.getPaddingRight();
        float height = view.getHeight() - view.getPaddingTop() - view.getPaddingBottom();
        if (width < 8f || height < 8f) {
            return;
        }
        float density = view.getResources().getDisplayMetrics().density;
        int percent = percentOf(view);
        if (percent < 0) {
            if (!loggedMiss && !tooThinForText(view, width, height, density)) {
                loggedMiss = true;
                XposedBridge.log("SettingsPlus: шкала без прогресса " + view.getClass().getName());
            }
            return;
        }
        if (kind == KIND_VOL && tooThinForText(view, width, height, density) && !inShade(view)) {
            sideBubble(view, Integer.toString(percent) + "%");
            remember(view);
            return;
        }
        if (kind == KIND_VOL && tooThinForText(view, width, height, density)) {
            return;
        }
        hideBubble(view);
        PrefsBus.pull(view.getContext());
        boolean dark = night(view.getContext());
        String label = Integer.toString(percent) + "%";
        String word = wordOf(kind);
        float scale = scaleOf("qs_pct_scale");
        float wordScale = scaleOf("qs_word_scale");
        float maxSize = Math.min(height * 0.42f, width * 0.28f);
        if (maxSize < 8f) {
            maxSize = 8f;
        }
        float numberSize = maxSize * scale;
        float wordSize = maxSize * wordScale;
        if (word != null) {
            wordSize = fit(word, wordSize, width * 0.92f);
            numberSize = fit(label, numberSize, width * 0.92f);
            place(view, canvas, dark, label, numberSize, word, wordSize, width, height);
        } else {
            numberSize = fit(label, numberSize, width * 0.92f);
            paint(dark, numberSize, view);
            float textWidth = PAINT.measureText(label);
            float x = view.getPaddingLeft() + (width - textWidth) / 2f;
            float y = view.getPaddingTop() + height / 2f - (PAINT.ascent() + PAINT.descent()) / 2f;
            canvas.drawText(label, x, y, PAINT);
        }
        remember(view);
        if (kind == KIND_BRIGHT && !loggedBright) {
            loggedBright = true;
            XposedBridge.log("SettingsPlus: процент яркости " + label + " " + view.getClass().getName());
        }
        if (kind == KIND_VOL && !loggedVol) {
            loggedVol = true;
            XposedBridge.log("SettingsPlus: процент громкости " + label + " " + view.getClass().getName());
        }
    }

    private static final java.util.HashMap<Class<?>, Boolean> SLIDER = new java.util.HashMap<Class<?>, Boolean>();

    private static boolean sliderClass(View view) {
        Class<?> type = view.getClass();
        Boolean known = SLIDER.get(type);
        if (known != null) {
            return known.booleanValue();
        }
        String name = type.getName().toLowerCase(Locale.ROOT);
        boolean yes = name.contains("seek") || name.contains("slider") || name.contains("bright")
                || name.contains("volume") || name.contains("progress") || name.contains("coui")
                || name.contains("toggle");
        if (SLIDER.size() < 800) {
            SLIDER.put(type, Boolean.valueOf(yes));
        }
        return yes;
    }

    private static final ArrayList<WeakReference<View>> TOUCH = new ArrayList<WeakReference<View>>();

    private static void rememberTouch(View view) {
        for (int i = TOUCH.size() - 1; i >= 0; i--) {
            View has = TOUCH.get(i).get();
            if (has == null) {
                TOUCH.remove(i);
                continue;
            }
            if (has == view) {
                return;
            }
        }
        if (TOUCH.size() > 8) {
            TOUCH.remove(0);
        }
        TOUCH.add(new WeakReference<View>(view));
    }

    private static void forgetTouch(View view) {
        for (int i = TOUCH.size() - 1; i >= 0; i--) {
            View has = TOUCH.get(i).get();
            if (has == null || has == view) {
                TOUCH.remove(i);
            }
        }
    }

    private static boolean dragging(View view) {
        View cursor = view;
        for (int i = 0; i < 8 && cursor != null; i++) {
            if (cursor.isPressed() || holding(cursor)) {
                return true;
            }
            if (!(cursor.getParent() instanceof View)) {
                break;
            }
            cursor = (View) cursor.getParent();
        }
        return false;
    }

    private static boolean holding(View view) {
        for (int i = TOUCH.size() - 1; i >= 0; i--) {
            if (TOUCH.get(i).get() == view) {
                return true;
            }
        }
        return false;
    }

    private static String wordOf(int kind) {
        if (!"1".equals(flag("qs_word_on", "1"))) {
            return null;
        }
        if (kind == KIND_BRIGHT) {
            return Tr.t("Яркость");
        }
        if (kind == KIND_VOL) {
            return Tr.t("Громкость");
        }
        return null;
    }

    private static float scaleOf(String key) {
        String raw = flag(key, "100");
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 40) {
                return 0.4f;
            }
            if (value > 100) {
                return 1f;
            }
            return value / 100f;
        } catch (Throwable t) {
            return 1f;
        }
    }

    private static float fit(String text, float size, float limit) {
        PAINT.setTextSize(size);
        float width = PAINT.measureText(text);
        int guard = 0;
        while (width > limit && PAINT.getTextSize() > 8f && guard < 8) {
            PAINT.setTextSize(PAINT.getTextSize() * 0.88f);
            width = PAINT.measureText(text);
            guard++;
        }
        return PAINT.getTextSize();
    }

    private static void paint(boolean dark, float size, View view) {
        PAINT.setStyle(Paint.Style.FILL);
        PAINT.setFakeBoldText(true);
        PAINT.setTextAlign(Paint.Align.LEFT);
        PAINT.setTextSize(size);
        float density = view.getResources().getDisplayMetrics().density;
        PAINT.setShadowLayer(density * 1.5f, 0f, 0f, dark ? 0xCC000000 : 0xE6FFFFFF);
        PAINT.setColor(dark ? 0xFFF4F6F8 : 0xFF101114);
    }

    private static void place(View view, Canvas canvas, boolean dark, String label, float numberSize,
            String word, float wordSize, float width, float height) {
        String pos = flag("qs_word_pos", "top");
        float wordY;
        float numberY;
        if ("bot".equals(pos)) {
            wordY = 0.78f;
            numberY = 0.32f;
        } else if ("mid".equals(pos)) {
            wordY = 0.38f;
            numberY = 0.72f;
        } else {
            wordY = 0.22f;
            numberY = 0.68f;
        }
        paint(dark, wordSize, view);
        float wordWidth = PAINT.measureText(word);
        float wordBase = view.getPaddingTop() + height * wordY - (PAINT.ascent() + PAINT.descent()) / 2f;
        canvas.drawText(word, view.getPaddingLeft() + (width - wordWidth) / 2f, wordBase, PAINT);
        paint(dark, numberSize, view);
        float numberWidth = PAINT.measureText(label);
        float numberBase = view.getPaddingTop() + height * numberY - (PAINT.ascent() + PAINT.descent()) / 2f;
        canvas.drawText(label, view.getPaddingLeft() + (width - numberWidth) / 2f, numberBase, PAINT);
    }

    private static TextView bubble;
    private static WindowManager bubbleWm;
    private static boolean bubbleOn;
    private static WeakReference<View> bubbleHost;
    private static String bubbleText = "";
    private static int bubbleX = -1;
    private static int bubbleY = -1;
    private static long bubbleAt;
    private static boolean bubbleFailed;
    private static final Runnable BUBBLE_HIDE = new Runnable() {
        @Override
        public void run() {
            if (SystemClock.uptimeMillis() - bubbleAt < bubbleTimeoutMs() - 100L) {
                return;
            }
            hideBubble(null);
        }
    };

    // Пока окошко на экране, проверяем, жива ли узкая панель. Нет панели — окошко гасим сразу.
    private static final Runnable BUBBLE_WATCH = new Runnable() {
        @Override
        public void run() {
            if (!bubbleOn || bubble == null) {
                return;
            }
            if (followPanel() && !panelAlive()) {
                hideBubble(null);
                return;
            }
            bubble.postDelayed(this, 200L);
        }
    };

    private static long bubbleTimeoutMs() {
        String raw = flag("qs_pct_bubble", "4");
        if ("panel".equals(raw)) {
            return 30000L;
        }
        int seconds = 4;
        try {
            seconds = Integer.parseInt(raw);
        } catch (Throwable ignored) {
        }
        if (seconds < 1) {
            seconds = 1;
        }
        if (seconds > 15) {
            seconds = 15;
        }
        return seconds * 1000L;
    }

    private static boolean followPanel() {
        return "panel".equals(flag("qs_pct_bubble", "4"));
    }

    private static boolean panelAlive() {
        View host = bubbleHost != null ? bubbleHost.get() : null;
        if (host == null) {
            return false;
        }
        if (!host.isAttachedToWindow() || !host.isShown()) {
            return false;
        }
        if (host.getWidth() < 4 || host.getHeight() < 4) {
            return false;
        }
        return true;
    }

    /** Тонкая вертикальная полоска: слово «Громкость» в неё не влезает читаемо. */
    private static boolean tooThinForText(View view, float width, float height, float density) {
        if (width >= density * 72f) {
            return false;
        }
        if (height < width * 1.6f) {
            return false;
        }
        float minReadable = density * 11f;
        PAINT.setTextSize(minReadable);
        float wordWidth = PAINT.measureText(Tr.t("Громкость"));
        return wordWidth > width * 0.9f;
    }

    private static boolean inShade(View view) {
        View cursor = view;
        for (int i = 0; i < 12 && cursor != null; i++) {
            String name = cursor.getClass().getName().toLowerCase(Locale.ROOT);
            String id = entry(cursor);
            if (name.contains("shade") || name.contains("qspanel") || name.contains("quicksettings")
                    || name.contains("notificationpanel") || name.contains("qscontainer")
                    || id.contains("shade") || id.contains("qs_panel") || id.contains("quick_settings")) {
                return true;
            }
            if (!(cursor.getParent() instanceof View)) {
                break;
            }
            cursor = (View) cursor.getParent();
        }
        return false;
    }

    private static void sideBubble(View bar, String text) {
        if (bubbleFailed || bar == null || !bar.isAttachedToWindow() || !bar.isShown()) {
            if (followPanel()) {
                hideBubble(null);
            }
            return;
        }
        try {
            float density = bar.getResources().getDisplayMetrics().density;
            int pad = Math.round(density * 10f);
            if (bubble == null) {
                TextView label = new TextView(bar.getContext());
                label.setTextColor(night(bar.getContext()) ? 0xFFF4F6F8 : 0xFF101114);
                label.setTypeface(Typeface.DEFAULT_BOLD);
                label.setGravity(Gravity.CENTER);
                label.setPadding(pad, Math.round(density * 6f), pad, Math.round(density * 6f));
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(night(bar.getContext()) ? 0xF0101114 : 0xF2F4F6F8);
                bg.setCornerRadius(density * 12f);
                label.setBackground(bg);
                bubble = label;
                bubbleWm = bar.getContext().getSystemService(WindowManager.class);
            }
            float scale = scaleOf("qs_pct_scale");
            bubble.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f * scale);
            if (!text.equals(bubbleText)) {
                bubbleText = text;
                bubble.setText(text);
            }
            int[] loc = new int[2];
            bar.getLocationOnScreen(loc);
            int box = Math.round(density * 52f);
            int x = loc[0] - box - pad;
            if (x < pad) {
                x = loc[0] + bar.getWidth() + pad;
            }
            int y = loc[1] + bar.getHeight() / 2 - box / 2;
            if (y < 0) {
                y = 0;
            }
            bubbleAt = SystemClock.uptimeMillis();
            bubbleHost = new WeakReference<View>(bar);
            final int placeX = x;
            final int placeY = y;
            if (bubbleQueued) {
                return;
            }
            bubbleQueued = true;
            bar.post(new Runnable() {
                @Override
                public void run() {
                    bubbleQueued = false;
                    showBubble(placeX, placeY);
                }
            });
        } catch (Throwable t) {
            bubbleFailed = true;
            hideBubble(null);
            XposedBridge.log("SettingsPlus: окошко узкой громкости не встало");
            XposedBridge.log(t);
        }
    }

    private static boolean bubbleQueued;

    private static void showBubble(int x, int y) {
        if (bubble == null || bubbleFailed) {
            return;
        }
        try {
            WindowManager.LayoutParams lp = bubbleParams(x, y);
            if (!bubbleOn) {
                bubbleWm.addView(bubble, lp);
                bubbleOn = true;
                XposedBridge.log("SettingsPlus: окошко узкой громкости");
            } else if (Math.abs(x - bubbleX) > 2 || Math.abs(y - bubbleY) > 2 || !bubbleText.equals(bubble.getText())) {
                bubbleWm.updateViewLayout(bubble, lp);
            }
            bubbleX = x;
            bubbleY = y;
            bubble.removeCallbacks(BUBBLE_HIDE);
            bubble.postDelayed(BUBBLE_HIDE, bubbleTimeoutMs());
            bubble.removeCallbacks(BUBBLE_WATCH);
            bubble.postDelayed(BUBBLE_WATCH, 200L);
        } catch (Throwable first) {
            try {
                WindowManager.LayoutParams lp = bubbleParams(x, y);
                lp.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
                if (!bubbleOn) {
                    bubbleWm.addView(bubble, lp);
                    bubbleOn = true;
                } else {
                    bubbleWm.updateViewLayout(bubble, lp);
                }
                bubbleX = x;
                bubbleY = y;
                bubble.removeCallbacks(BUBBLE_HIDE);
                bubble.postDelayed(BUBBLE_HIDE, bubbleTimeoutMs());
                bubble.removeCallbacks(BUBBLE_WATCH);
                bubble.postDelayed(BUBBLE_WATCH, 200L);
            } catch (Throwable second) {
                bubbleFailed = true;
                hideBubble(null);
                XposedBridge.log("SettingsPlus: окошко узкой громкости не встало");
                XposedBridge.log(second);
            }
        }
    }

    private static WindowManager.LayoutParams bubbleParams(int x, int y) {
        // 2006 — TYPE_SYSTEM_OVERLAY. Касания не берёт и не делит слой с панелью громкости.
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                2006,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = x;
        lp.y = y;
        lp.setTitle("settings1plus-volume");
        return lp;
    }

    private static void hideBubble(View host) {
        if (host != null && bubbleHost != null && bubbleHost.get() != null && bubbleHost.get() != host) {
            return;
        }
        bubbleText = "";
        bubbleX = -1;
        bubbleY = -1;
        bubbleHost = null;
        if (!bubbleOn || bubble == null || bubbleWm == null) {
            bubbleOn = false;
            return;
        }
        try {
            bubble.removeCallbacks(BUBBLE_HIDE);
            bubble.removeCallbacks(BUBBLE_WATCH);
            bubbleWm.removeViewImmediate(bubble);
        } catch (Throwable ignored) {
        }
        bubbleOn = false;
    }

    private static int percentOf(View view) {
        int progress = Integer.MIN_VALUE;
        int max = Integer.MIN_VALUE;
        int min = 0;
        if (view instanceof ProgressBar) {
            ProgressBar bar = (ProgressBar) view;
            progress = bar.getProgress();
            max = bar.getMax();
            if (Build.VERSION.SDK_INT >= 26) {
                min = bar.getMin();
            }
        } else {
            progress = readInt(view, "getProgress", "mProgress", "mCurProgress", "progress");
            max = readInt(view, "getMax", "mMax", "max");
            min = readInt(view, "getMin", "mMin");
            if (min == Integer.MIN_VALUE) {
                min = 0;
            }
        }
        if (progress == Integer.MIN_VALUE || max == Integer.MIN_VALUE) {
            return -1;
        }
        int span = max - min;
        if (span <= 0) {
            return -1;
        }
        if (progress < min) {
            progress = min;
        }
        if (progress > max) {
            progress = max;
        }
        int percent = Math.round((progress - min) * 100f / span);
        if (percent < 0) {
            return 0;
        }
        if (percent > 100) {
            return 100;
        }
        return percent;
    }

    private static int readInt(Object target, String... names) {
        for (int i = 0; i < names.length; i++) {
            String name = names[i];
            try {
                Method method = target.getClass().getMethod(name);
                Object value = method.invoke(target);
                if (value instanceof Number) {
                    return ((Number) value).intValue();
                }
            } catch (Throwable ignored) {
            }
            try {
                java.lang.reflect.Field field = findField(target.getClass(), name);
                if (field != null) {
                    field.setAccessible(true);
                    Object value = field.get(target);
                    if (value instanceof Number) {
                        return ((Number) value).intValue();
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return Integer.MIN_VALUE;
    }

    private static java.lang.reflect.Field findField(Class<?> type, String name) {
        Class<?> cursor = type;
        while (cursor != null && cursor != Object.class) {
            try {
                return cursor.getDeclaredField(name);
            } catch (Throwable ignored) {
            }
            cursor = cursor.getSuperclass();
        }
        return null;
    }

    private static int kindOf(View view) {
        try {
            Object cached = view.getTag(TAG_KIND);
            if (cached instanceof Integer) {
                return ((Integer) cached).intValue();
            }
            String own = view.getClass().getName().toLowerCase(Locale.ROOT);
            Integer known = CLASS_KIND.get(own);
            if (known != null && known.intValue() == KIND_NO) {
                view.setTag(TAG_KIND, Integer.valueOf(KIND_NO));
                return KIND_NO;
            }
            int kind = KIND_NO;
            View cursor = view;
            for (int i = 0; i < 14 && cursor != null; i++) {
                String name = cursor.getClass().getName().toLowerCase(Locale.ROOT);
                String id = entry(cursor);
                int described = described(cursor);
                if (described != KIND_NO) {
                    kind = described;
                    break;
                }
                if (name.contains("brightness") || id.contains("brightness")) {
                    kind = KIND_BRIGHT;
                    break;
                }
                if (name.contains("volume") || id.contains("volume")) {
                    kind = KIND_VOL;
                    break;
                }
                if (!(cursor.getParent() instanceof View)) {
                    break;
                }
                cursor = (View) cursor.getParent();
            }
            if (kind == KIND_NO && !looksLikeSlider(own)) {
                CLASS_KIND.put(own, Integer.valueOf(KIND_NO));
            }
            // Отказ пишем только у уже вставленного вида. Иначе шкала, нарисованная до родителя, замолкает навсегда.
            if (kind != KIND_NO || view.isAttachedToWindow()) {
                view.setTag(TAG_KIND, Integer.valueOf(kind));
            }
            return kind;
        } catch (Throwable t) {
            return KIND_NO;
        }
    }

    private static int described(View view) {
        CharSequence text;
        try {
            text = view.getContentDescription();
        } catch (Throwable ignored) {
            return KIND_NO;
        }
        if (text == null || text.length() == 0) {
            return KIND_NO;
        }
        String low = text.toString().toLowerCase(Locale.ROOT);
        if (low.contains("яркост") || low.contains("bright")) {
            return KIND_BRIGHT;
        }
        if (low.contains("громкост") || low.contains("volume")) {
            return KIND_VOL;
        }
        return KIND_NO;
    }

    private static boolean looksLikeSlider(String name) {
        return name.contains("seekbar") || name.contains("slider") || name.contains("coui");
    }

    private static String entry(View view) {
        try {
            int id = view.getId();
            if (id == 0 || id == View.NO_ID) {
                return "";
            }
            return view.getResources().getResourceEntryName(id).toLowerCase(Locale.ROOT);
        } catch (Throwable t) {
            return "";
        }
    }

    private static boolean night(Context context) {
        Tr.attach(context);
        if (context == null) {
            return true;
        }
        int mode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode != Configuration.UI_MODE_NIGHT_NO;
    }

    private static boolean enabled(int kind) {
        if (kind == KIND_BRIGHT) {
            return "1".equals(flag("qs_pct_bright", "1"));
        }
        if (kind == KIND_VOL) {
            return "1".equals(flag("qs_pct_vol", "1"));
        }
        return false;
    }

    private static boolean dragOnly() {
        return "1".equals(flag("qs_pct_drag", "0"));
    }

    private static void remember(View view) {
        for (int i = SEEN.size() - 1; i >= 0; i--) {
            View has = SEEN.get(i).get();
            if (has == null) {
                SEEN.remove(i);
                continue;
            }
            if (has == view) {
                ensureReceiver(view.getContext());
                return;
            }
        }
        if (SEEN.size() > 24) {
            SEEN.remove(0);
        }
        SEEN.add(new WeakReference<View>(view));
        ensureReceiver(view.getContext());
    }

    private static void ensureReceiver(Context context) {
        Tr.attach(context);
        if (receiverOn || context == null) {
            return;
        }
        final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                try {
                    PrefsBus.take(intent);
                    PrefsBus.pull(ctx);
                    prefsAt = 0L;
                    xprefsAt = 0L;
                    for (int i = SEEN.size() - 1; i >= 0; i--) {
                        View view = SEEN.get(i).get();
                        if (view == null) {
                            SEEN.remove(i);
                            continue;
                        }
                        view.postInvalidateOnAnimation();
                    }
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
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: приёмник процентов не встал");
        }
    }

    private static String flag(String key, String fallback) {
        String live = PrefsBus.peek(key);
        if (live != null && live.length() > 0) {
            return live;
        }
        String fromXposed = xposedFlag(key);
        if (fromXposed != null) {
            return fromXposed;
        }
        String xml = prefs();
        if (xml == null || xml.length() == 0) {
            return fallback;
        }
        String needle = "name=\"" + key + "\">";
        int at = xml.indexOf(needle);
        if (at < 0) {
            return fallback;
        }
        int start = at + needle.length();
        int end = xml.indexOf('<', start);
        if (end < start) {
            return fallback;
        }
        String value = xml.substring(start, end).trim();
        if (value.length() == 0) {
            return fallback;
        }
        return value;
    }

    private static String xposedFlag(String key) {
        try {
            long now = SystemClock.uptimeMillis();
            if (!xprefsTried || xprefs == null || now - xprefsAt > 400L) {
                xprefsTried = true;
                xprefsAt = now;
                Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
                Object prefs = clazz.getConstructor(String.class, String.class)
                        .newInstance("ru.nickstokes215.settings1plus", "targets");
                try {
                    clazz.getMethod("makeWorldReadable").invoke(prefs);
                } catch (Throwable ignored) {
                }
                try {
                    clazz.getMethod("reload").invoke(prefs);
                } catch (Throwable ignored) {
                }
                xprefs = prefs;
            } else if (now - xprefsAt > 200L) {
                xprefsAt = now;
                try {
                    xprefs.getClass().getMethod("reload").invoke(xprefs);
                } catch (Throwable ignored) {
                }
            }
            if (xprefs == null) {
                return null;
            }
            Object value = xprefs.getClass().getMethod("getString", String.class, String.class)
                    .invoke(xprefs, key, null);
            if (!(value instanceof String) || ((String) value).length() == 0) {
                return null;
            }
            return (String) value;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String prefs() {
        long now = SystemClock.uptimeMillis();
        if (now - prefsAt < 400L && prefsXml != null) {
            return prefsXml;
        }
        prefsAt = now;
        String[] paths = {
                "/data/user/0/ru.nickstokes215.settings1plus/shared_prefs/targets.xml",
                "/data/data/ru.nickstokes215.settings1plus/shared_prefs/targets.xml"
        };
        for (int i = 0; i < paths.length; i++) {
            String text = read(paths[i]);
            if (text != null) {
                prefsXml = text;
                return text;
            }
        }
        prefsXml = "";
        return "";
    }

    private static String read(String path) {
        FileInputStream in = null;
        try {
            File file = new File(path);
            if (!file.isFile() || file.length() > 200000L) {
                return null;
            }
            in = new FileInputStream(file);
            byte[] buf = new byte[(int) file.length()];
            int got = 0;
            while (got < buf.length) {
                int n = in.read(buf, got, buf.length - got);
                if (n < 0) {
                    break;
                }
                got += n;
            }
            return new String(buf, 0, got, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
