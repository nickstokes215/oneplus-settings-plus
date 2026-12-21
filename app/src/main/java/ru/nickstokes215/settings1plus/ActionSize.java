package ru.nickstokes215.settings1plus;

import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Кнопки действий в шторке. Масштаб их накладывал друг на друга и тормозил шторку.
 * Здесь ряд становится выше, а между кнопками появляется зазор. Сами они не масштабируются.
 */
public final class ActionSize {

    private ActionSize() {
    }

    public static void install(ClassLoader loader) {
        int hooked = 0;
        if (hookList(loader, "com.android.internal.widget.NotificationActionListLayout")) {
            hooked++;
        }
        if (hookList(loader, "com.oplus.systemui.statusbar.notification.row.OplusNotificationActionListLayout")) {
            hooked++;
        }
        XposedBridge.log("SettingsPlus: ряды кнопок уведомлений, классов " + hooked);
    }

    private static boolean hookList(ClassLoader loader, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClass(name, loader);
            XposedBridge.hookAllMethods(clazz, "onMeasure", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (param.thisObject instanceof ViewGroup) {
                            prepare((ViewGroup) param.thisObject, param);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void prepare(ViewGroup row, XC_MethodHook.MethodHookParam param) {
        int height = px(row, targetDp());
        if (height <= 0) {
            clear(row);
            return;
        }
        int gap = px(row, gapDp());
        raise(row, "mRegularHeight", height);
        raise(row, "mEmphasizedHeight", height);
        row.setMinimumHeight(height);
        int visible = 0;
        for (int i = 0; i < row.getChildCount(); i++) {
            if (row.getChildAt(i).getVisibility() == View.VISIBLE) {
                visible++;
            }
        }
        int seen = 0;
        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            child.setScaleX(1f);
            child.setScaleY(1f);
            if (!(child.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) {
                continue;
            }
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) child.getLayoutParams();
            int left = 0;
            int right = 0;
            if (child.getVisibility() == View.VISIBLE && visible > 1) {
                left = seen == 0 ? 0 : gap / 2;
                right = seen == visible - 1 ? 0 : gap / 2;
                seen++;
            }
            if (lp.height != height || lp.leftMargin != left || lp.rightMargin != right) {
                lp.height = height;
                lp.leftMargin = left;
                lp.rightMargin = right;
                child.setLayoutParams(lp);
            }
            child.setMinimumHeight(height);
            if (child instanceof TextView) {
                TextView text = (TextView) child;
                if (text.getMinHeight() < height) {
                    text.setMinHeight(height);
                    text.setGravity(android.view.Gravity.CENTER);
                }
            }
        }
        if (param.args != null && param.args.length >= 2 && param.args[1] instanceof Integer) {
            int spec = ((Integer) param.args[1]).intValue();
            int size = View.MeasureSpec.getSize(spec);
            int mode = View.MeasureSpec.getMode(spec);
            if (mode == View.MeasureSpec.UNSPECIFIED || size < height) {
                param.args[1] = Integer.valueOf(View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
            }
        }
    }

    private static void clear(ViewGroup row) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            child.setScaleX(1f);
            child.setScaleY(1f);
        }
    }

    private static void raise(View view, String field, int want) {
        try {
            java.lang.reflect.Field found = null;
            Class<?> type = view.getClass();
            while (type != null && found == null) {
                try {
                    found = type.getDeclaredField(field);
                } catch (Throwable ignored) {
                    type = type.getSuperclass();
                }
            }
            if (found == null) {
                return;
            }
            found.setAccessible(true);
            if (found.getInt(view) != want) {
                found.setInt(view, want);
            }
        } catch (Throwable ignored) {
        }
    }

    private static int targetDp() {
        int mode = minDp();
        if (mode >= 64) {
            return 60;
        }
        if (mode >= 56) {
            return 54;
        }
        if (mode >= 48) {
            return 48;
        }
        return 0;
    }

    private static int gapDp() {
        int mode = minDp();
        if (mode >= 64) {
            return 16;
        }
        if (mode >= 56) {
            return 12;
        }
        if (mode >= 48) {
            return 8;
        }
        return 0;
    }

    private static int minDp() {
        String raw = flag("ntf_action_dp", "48");
        try {
            return Integer.parseInt(raw.trim());
        } catch (Throwable ignored) {
            return 48;
        }
    }

    private static int px(View view, int dp) {
        if (dp <= 0) {
            return 0;
        }
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, view.getResources().getDisplayMetrics()));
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
