package ru.nickstokes215.settings1plus;

import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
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
        int minDp = minDp();
        if (!(view instanceof TextView) && !(view instanceof ImageView)) {
            return;
        }
        if (!actionButton(view)) {
            return;
        }
        if (minDp <= 0) {
            restore(view);
            return;
        }
        int want = dp(view, minDp);
        int extra = dp(view, minDp >= 64 ? 12 : minDp >= 56 ? 8 : 6);
        int[] base = basePadding(view);
        int top = base[1] + extra;
        int bottom = base[3] + extra;
        if (view.getPaddingTop() != top || view.getPaddingBottom() != bottom || view.getMinimumHeight() < want) {
            view.setPadding(base[0], top, base[2], bottom);
            view.setMinimumHeight(want);
            if (view instanceof TextView) {
                ((TextView) view).setMinHeight(want);
            }
            if (view instanceof ImageView) {
                view.setMinimumWidth(want);
            }
        }
        View parent = view.getParent() instanceof View ? (View) view.getParent() : null;
        if (parent != null && parent.isClickable()) {
            if (parent.getMinimumHeight() < want) {
                parent.setMinimumHeight(want);
            }
            ViewGroup.LayoutParams lp = parent.getLayoutParams();
            if (lp != null && lp.height > 0 && lp.height < want) {
                lp.height = want;
                parent.setLayoutParams(lp);
            }
        }
    }

    private static void restore(View view) {
        Object mark = view.getTag(TAG);
        if (!(mark instanceof int[])) {
            return;
        }
        int[] base = (int[]) mark;
        view.setPadding(base[0], base[1], base[2], base[3]);
    }

    private static int[] basePadding(View view) {
        Object mark = view.getTag(TAG);
        if (mark instanceof int[]) {
            return (int[]) mark;
        }
        int[] base = new int[] {
                view.getPaddingLeft(), view.getPaddingTop(),
                view.getPaddingRight(), view.getPaddingBottom()
        };
        view.setTag(TAG, base);
        return base;
    }

    /** Кнопка внутри блока действий уведомления, не плитка и не заголовок списка. */
    private static boolean actionButton(View view) {
        if (!view.isClickable() && !(view.getParent() instanceof View && ((View) view.getParent()).isClickable())) {
            return false;
        }
        boolean action = false;
        boolean shade = false;
        View walk = view;
        for (int i = 0; i < 6 && walk != null; i++) {
            String type = walk.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (type.contains("qstile") || type.contains("quicksettings") || type.contains(".qs.")) {
                return false;
            }
            if (type.contains("notification") || type.contains("expandable")) {
                shade = true;
            }
            String id = entry(walk);
            if ("actions".equals(id) || id.contains("action_container") || id.contains("notification_action")
                    || id.endsWith("_actions") || type.contains("notificationaction")
                    || type.contains("emphasizednotification")) {
                action = true;
            }
            if (!(walk.getParent() instanceof View)) {
                break;
            }
            walk = (View) walk.getParent();
        }
        if (!action || !shade) {
            return false;
        }
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text == null || text.length() == 0 || text.length() > 48) {
                return false;
            }
        }
        return true;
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
