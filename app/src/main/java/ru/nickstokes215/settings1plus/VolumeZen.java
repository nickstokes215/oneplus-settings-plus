package ru.nickstokes215.settings1plus;

import android.app.NotificationManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Круглая кнопка «Не беспокоить» на панели громкости, в ряду «Ещё» и «Субтитры».
 * Только SystemUI. Чужая вёрстка не перестраивается, кнопка добавляется рядом.
 */
public final class VolumeZen {

    public static final String KEY = "volume_zen";
    private static final int TAG = 0x51a7ce11;
    private static final int TYPE_VOLUME_OVERLAY = 2020;

    private static boolean hooked;

    private VolumeZen() {
    }

    public static void install() {
        if (hooked) {
            return;
        }
        hooked = true;
        try {
            XposedBridge.hookAllMethods(TextView.class, "setText", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof TextView) {
                        consider((TextView) param.thisObject);
                    }
                }
            });
            XposedBridge.log((String) "SettingsPlus: кнопка не беспокоить");
        } catch (Throwable t) {
            XposedBridge.log((String) ("SettingsPlus: кнопка громкости не встала: " + t));
        }
    }

    private static void consider(TextView view) {
        try {
            if (!enabled()) {
                return;
            }
            CharSequence raw = view.getText();
            if (raw == null) {
                return;
            }
            String text = raw.toString().trim().toLowerCase(Locale.ROOT);
            if (!label(text)) {
                return;
            }
            view.post(() -> attach(view));
        } catch (Throwable ignored) {
        }
    }

    private static boolean label(String text) {
        if (text.length() == 0 || text.length() > 20) {
            return false;
        }
        return "ещё".equals(text) || "еще".equals(text) || "more".equals(text)
                || "субтитры".equals(text) || "subtitles".equals(text) || "captions".equals(text)
                || text.contains("субтитр");
    }

    private static void attach(TextView anchor) {
        try {
            if (!enabled() || !panel(anchor)) {
                return;
            }
            ViewGroup row = bar(anchor);
            if (row == null) {
                return;
            }
            for (int i = 0; i < row.getChildCount(); i++) {
                if (Boolean.TRUE.equals(row.getChildAt(i).getTag(TAG))) {
                    paint((ImageView) row.getChildAt(i));
                    return;
                }
            }
            float density = anchor.getResources().getDisplayMetrics().density;
            int size = anchor.getHeight();
            if (size < 8 && anchor.getParent() instanceof View) {
                size = ((View) anchor.getParent()).getHeight();
            }
            if (size < 8) {
                size = Math.round(36f * density);
            }
            int cap = Math.round(48f * density);
            if (size > cap) {
                size = cap;
            }
            ImageView button = new ImageView(anchor.getContext());
            button.setTag(TAG, Boolean.TRUE);
            button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            int pad = Math.round(size * 0.16f);
            button.setPadding(pad, pad, pad, pad);
            button.setContentDescription("Не беспокоить");
            button.setClickable(true);
            button.setOnClickListener(v -> {
                flip(v.getContext());
                paint((ImageView) v);
            });
            paint(button);
            ViewGroup.LayoutParams lp;
            if (row instanceof LinearLayout) {
                LinearLayout.LayoutParams box = new LinearLayout.LayoutParams(size, size);
                box.gravity = Gravity.CENTER_VERTICAL;
                box.rightMargin = Math.round(8f * density);
                lp = box;
            } else {
                lp = new ViewGroup.LayoutParams(size, size);
            }
            row.addView(button, 0, lp);
        } catch (Throwable ignored) {
        }
    }

    /** Ряд, в котором лежат «Ещё» и «Субтитры», а не вся панель громкости. */
    private static ViewGroup bar(TextView anchor) {
        ViewGroup fallback = null;
        View cursor = anchor;
        for (int i = 0; i < 5 && cursor.getParent() instanceof ViewGroup; i++) {
            ViewGroup parent = (ViewGroup) cursor.getParent();
            int labels = 0;
            int count = parent.getChildCount();
            for (int c = 0; c < count && c < 8; c++) {
                if (label(ownLabel(parent.getChildAt(c)))) {
                    labels++;
                }
            }
            if (labels >= 2 && count <= 8) {
                return parent;
            }
            if (fallback == null && count >= 2 && count <= 8) {
                fallback = parent;
            }
            cursor = parent;
        }
        if (fallback != null) {
            return fallback;
        }
        return anchor.getParent() instanceof ViewGroup ? (ViewGroup) anchor.getParent() : null;
    }

    private static String ownLabel(View view) {
        return ownLabel(view, 0);
    }

    private static String ownLabel(View view, int depth) {
        if (view == null || depth > 5) {
            return "";
        }
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            return text == null ? "" : text.toString().trim().toLowerCase(Locale.ROOT);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            int count = Math.min(group.getChildCount(), 4);
            for (int i = 0; i < count; i++) {
                String text = ownLabel(group.getChildAt(i), depth + 1);
                if (label(text)) {
                    return text;
                }
            }
        }
        return "";
    }

    private static boolean panel(View view) {
        if (volumeName(view) || volumeWindow(view)) {
            return true;
        }
        String text = view instanceof TextView && ((TextView) view).getText() != null
                ? ((TextView) view).getText().toString().trim().toLowerCase(Locale.ROOT) : "";
        boolean caption = text.contains("субтитр") || "subtitles".equals(text) || "captions".equals(text);
        if (!nearSeek(view)) {
            return false;
        }
        if (caption) {
            return true;
        }
        View root = view.getRootView();
        if (root == null) {
            return false;
        }
        int sw = view.getResources().getDisplayMetrics().widthPixels;
        int sh = view.getResources().getDisplayMetrics().heightPixels;
        int w = root.getWidth();
        int h = root.getHeight();
        if (w <= 0 || h <= 0) {
            return false;
        }
        return w < sw * 0.92f || h < sh * 0.8f;
    }

    private static boolean volumeWindow(View view) {
        View root = view.getRootView();
        if (root == null || !(root.getLayoutParams() instanceof android.view.WindowManager.LayoutParams)) {
            return false;
        }
        android.view.WindowManager.LayoutParams lp =
                (android.view.WindowManager.LayoutParams) root.getLayoutParams();
        if (lp.type == TYPE_VOLUME_OVERLAY) {
            return true;
        }
        CharSequence title = lp.getTitle();
        return title != null && title.toString().toLowerCase(Locale.ROOT).contains("volume");
    }

    private static boolean volumeName(View start) {
        View cursor = start;
        for (int i = 0; i < 12 && cursor != null; i++) {
            if (cursor.getClass().getName().toLowerCase(Locale.ROOT).contains("volume")) {
                return true;
            }
            int id = cursor.getId();
            if (id != View.NO_ID) {
                try {
                    String name = cursor.getResources().getResourceEntryName(id).toLowerCase(Locale.ROOT);
                    if (name.contains("volume")) {
                        return true;
                    }
                } catch (Throwable ignored) {
                }
            }
            cursor = cursor.getParent() instanceof View ? (View) cursor.getParent() : null;
        }
        return false;
    }

    private static boolean nearSeek(View view) {
        View cursor = view;
        for (int i = 0; i < 6 && cursor != null; i++) {
            if (cursor instanceof ViewGroup && seek((ViewGroup) cursor, 0)) {
                return true;
            }
            cursor = cursor.getParent() instanceof View ? (View) cursor.getParent() : null;
        }
        return false;
    }

    private static boolean seek(ViewGroup group, int depth) {
        if (depth > 4) {
            return false;
        }
        int count = Math.min(group.getChildCount(), 12);
        for (int i = 0; i < count; i++) {
            View child = group.getChildAt(i);
            if (child instanceof SeekBar) {
                return true;
            }
            if (child instanceof ViewGroup && seek((ViewGroup) child, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    private static void paint(ImageView button) {
        boolean on = on(button.getContext());
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(on ? Color.WHITE : Color.argb(56, 255, 255, 255));
        button.setBackground(circle);
        button.setImageBitmap(Glyph.bell(on ? Color.BLACK : Color.WHITE));
    }

    private static boolean on(Context context) {
        try {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return false;
            }
            return nm.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void flip(Context context) {
        try {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            int now = nm.getCurrentInterruptionFilter();
            int next = now == NotificationManager.INTERRUPTION_FILTER_ALL
                    ? NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    : NotificationManager.INTERRUPTION_FILTER_ALL;
            try {
                nm.setInterruptionFilter(next);
            } catch (Throwable ignored) {
                Settings.Global.putInt(context.getContentResolver(), "zen_mode",
                        next == NotificationManager.INTERRUPTION_FILTER_ALL ? 0 : 1);
            }
        } catch (Throwable t) {
            XposedBridge.log((String) ("SettingsPlus: не беспокоить: " + t));
        }
    }

    private static long readAt;
    private static String cached = "1";

    private static boolean enabled() {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - readAt < 1500L) {
            return !"0".equals(cached);
        }
        readAt = now;
        try {
            Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
            Object prefs = clazz.getConstructor(String.class, String.class)
                    .newInstance("ru.nickstokes215.settings1plus", "targets");
            try {
                clazz.getMethod("makeWorldReadable").invoke(prefs);
            } catch (Throwable ignored) {
            }
            clazz.getMethod("reload").invoke(prefs);
            Object value = clazz.getMethod("getString", String.class, String.class).invoke(prefs, KEY, "1");
            cached = value instanceof String && ((String) value).length() > 0 ? (String) value : "1";
        } catch (Throwable ignored) {
            cached = "1";
        }
        return !"0".equals(cached);
    }
}
