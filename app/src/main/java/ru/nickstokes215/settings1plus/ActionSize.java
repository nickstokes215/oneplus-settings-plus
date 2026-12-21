package ru.nickstokes215.settings1plus;

import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Кнопки действий в шторке делят ширину карточки поровну.
 * Две кнопки — по половине, три — по трети. Чуть выше, без масштаба и без обрезки текста.
 */
public final class ActionSize {

    private static final ThreadLocal<Boolean> BUSY = new ThreadLocal<Boolean>();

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
            XC_MethodHook spread = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (param.thisObject instanceof ViewGroup) {
                            spread((ViewGroup) param.thisObject);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            };
            XposedBridge.hookAllMethods(clazz, "onLayout", spread);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void spread(ViewGroup row) {
        if (Boolean.TRUE.equals(BUSY.get())) {
            return;
        }
        if (minDp() <= 0 || row.getWidth() <= 0 || row.getHeight() <= 0) {
            return;
        }
        int count = 0;
        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            if (child != null && child.getVisibility() == View.VISIBLE) {
                count++;
            }
        }
        if (count == 0) {
            return;
        }
        int gap = px(row, 8);
        int innerW = row.getWidth() - row.getPaddingLeft() - row.getPaddingRight();
        int innerH = row.getHeight() - row.getPaddingTop() - row.getPaddingBottom();
        if (innerW < px(row, 48) || innerH < px(row, 24)) {
            return;
        }
        int each = (innerW - gap * Math.max(0, count - 1)) / count;
        if (each < px(row, 36)) {
            return;
        }
        boolean rtl = row.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        int x = rtl ? row.getWidth() - row.getPaddingRight() : row.getPaddingLeft();
        int top = row.getPaddingTop();
        int bottom = top + innerH;
        BUSY.set(Boolean.TRUE);
        try {
            for (int i = 0; i < row.getChildCount(); i++) {
                View child = row.getChildAt(i);
                if (child == null || child.getVisibility() != View.VISIBLE) {
                    continue;
                }
                child.setScaleX(1f);
                child.setScaleY(1f);
                child.setTranslationX(0f);
                child.setTranslationY(0f);
                int left;
                int right;
                if (rtl) {
                    right = x;
                    left = right - each;
                    x = left - gap;
                } else {
                    left = x;
                    right = left + each;
                    x = right + gap;
                }
                if (child instanceof TextView) {
                    TextView text = (TextView) child;
                    text.setGravity(Gravity.CENTER);
                    text.setSingleLine(true);
                    text.setEllipsize(TextUtils.TruncateAt.END);
                    int side = px(row, 10);
                    if (text.getPaddingLeft() != side || text.getPaddingTop() != 0) {
                        text.setPadding(side, 0, side, 0);
                    }
                }
                child.measure(
                        View.MeasureSpec.makeMeasureSpec(each, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(innerH, View.MeasureSpec.EXACTLY));
                child.layout(left, top, right, bottom);
            }
        } finally {
            BUSY.set(Boolean.FALSE);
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

    private static int px(View view, int dp) {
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
