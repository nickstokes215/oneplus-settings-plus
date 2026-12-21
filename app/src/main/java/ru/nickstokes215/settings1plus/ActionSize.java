package ru.nickstokes215.settings1plus;

import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Кнопки действий под текстом уведомления. Одинаково для всех приложений:
 * их рисует SystemUI, не само приложение.
 */
public final class ActionSize {

    private static final int TAG = 0x51a71021;

    private ActionSize() {
    }

    public static void install(ClassLoader loader) {
        try {
            Class<?> text = XposedHelpers.findClass("android.widget.TextView", loader);
            Class<?> image = XposedHelpers.findClass("android.widget.ImageView", loader);
            XC_MethodHook hook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (param.thisObject instanceof View) {
                            grow((View) param.thisObject);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            };
            XposedBridge.hookAllMethods(text, "onLayout", hook);
            XposedBridge.hookAllMethods(image, "onLayout", hook);
            XposedBridge.log("SettingsPlus: кнопки уведомлений слушаются");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: кнопки уведомлений не хукаются");
            XposedBridge.log(t);
        }
    }

    private static void grow(View view) {
        if (!(view instanceof TextView)) {
            return;
        }
        TextView text = (TextView) view;
        if (!actionButton(text)) {
            return;
        }
        undoPadding(text);
        int minDp = minDp();
        View pill = pillOf(text);
        if (minDp <= 0) {
            return;
        }
        int want = dp(text, minDp);
        text.setGravity(Gravity.CENTER);
        text.setMinHeight(want);
        text.setMinimumHeight(want);
        lift(pill, want);
        if (pill != text) {
            lift(text, want);
        }
        View row = pill.getParent() instanceof View ? (View) pill.getParent() : null;
        if (row instanceof ViewGroup) {
            ((ViewGroup) row).setClipChildren(false);
            ((ViewGroup) row).setClipToPadding(false);
            if (row.getMinimumHeight() < want) {
                row.setMinimumHeight(want);
            }
        }
    }

    /** Лишний внутренний отступ сжимал буквы. Возвращаем исходный. */
    private static void undoPadding(TextView text) {
        Object mark = text.getTag(TAG);
        if (mark instanceof int[]) {
            int[] base = (int[]) mark;
            text.setPadding(base[0], base[1], base[2], base[3]);
        }
    }

    private static void lift(View view, int want) {
        if (view.getMinimumHeight() < want) {
            view.setMinimumHeight(want);
        }
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp == null) {
            return;
        }
        if (lp.height != want) {
            lp.height = want;
            view.setLayoutParams(lp);
        }
    }

    private static View pillOf(TextView text) {
        if (text.isClickable()) {
            return text;
        }
        if (text.getParent() instanceof View && ((View) text.getParent()).isClickable()) {
            return (View) text.getParent();
        }
        return text;
    }

    /** Короткий текст в ряду кнопок уведомления. Заголовок секции сюда не входит. */
    private static boolean actionButton(TextView view) {
        CharSequence raw = view.getText();
        if (raw == null) {
            return false;
        }
        String text = raw.toString().trim();
        if (text.length() == 0 || text.length() > 36 || text.indexOf('\n') >= 0) {
            return false;
        }
        float density = view.getResources().getDisplayMetrics().density;
        if (view.getTextSize() >= 18f * density && view.getWidth() > Math.round(140f * density)) {
            return false;
        }
        View pill = pillOf(view);
        if (!inNotification(pill)) {
            return false;
        }
        int height = pill.getHeight();
        if (height > dp(view, 88)) {
            return false;
        }
        return actionRow(pill);
    }

    private static boolean actionRow(View pill) {
        String id = entry(pill);
        String type = pill.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        View parent = pill.getParent() instanceof View ? (View) pill.getParent() : null;
        if (parent != null) {
            id = id + " " + entry(parent);
            type = type + " " + parent.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        }
        if (id.contains("action") || type.contains("action")) {
            return true;
        }
        if (!(parent instanceof ViewGroup)) {
            return false;
        }
        if (parent instanceof LinearLayout
                && ((LinearLayout) parent).getOrientation() != LinearLayout.HORIZONTAL) {
            return false;
        }
        int buttons = 0;
        ViewGroup group = (ViewGroup) parent;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (!child.isClickable() && !(child instanceof ViewGroup)) {
                continue;
            }
            buttons++;
        }
        return buttons >= 2;
    }

    private static boolean inNotification(View view) {
        View walk = view;
        for (int i = 0; i < 8 && walk != null; i++) {
            String type = walk.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (type.contains("qstile") || type.contains("quicksettings") || type.contains(".qs.")) {
                return false;
            }
            if (type.contains("notification") || type.contains("expandable")) {
                return true;
            }
            if (!(walk.getParent() instanceof View)) {
                break;
            }
            walk = (View) walk.getParent();
        }
        return false;
    }

    private static String entry(View view) {
        try {
            int id = view.getId();
            if (id == View.NO_ID || id == 0) {
                return "";
            }
            return view.getResources().getResourceEntryName(id).toLowerCase(java.util.Locale.ROOT);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static int minDp() {
        String raw = flag("ntf_action_dp", "48");
        try {
            return Integer.parseInt(raw.trim());
        } catch (Throwable ignored) {
            return 48;
        }
    }

    private static int dp(View view, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, view.getResources().getDisplayMetrics()));
    }

    private static String flag(String key, String fallback) {
        String live = PrefsBus.peek(key);
        if (live != null && live.length() > 0) {
            return live;
        }
        try {
            Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
            Object prefs = clazz.getConstructor(String.class, String.class)
                    .newInstance("ru.nickstokes215.settings1plus", "targets");
            try {
                clazz.getMethod("reload").invoke(prefs);
            } catch (Throwable ignored) {
            }
            Object value = clazz.getMethod("getString", String.class, String.class).invoke(prefs, key, null);
            if (value instanceof String && ((String) value).length() > 0) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }
}
