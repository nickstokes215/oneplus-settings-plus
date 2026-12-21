package ru.nickstokes215.settings1plus;

import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Кнопки действий в шторке. Высоту получает сам ряд, карточка под него подрастает.
 * Подпись остаётся по центру кнопки. Масштаб не используем: от него кнопки наезжали.
 */
public final class ActionSize {

    private static final int TAG = 0x51a71024;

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
                            grow((ViewGroup) param.thisObject);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            XposedBridge.hookAllMethods(clazz, "onLayout", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (param.thisObject instanceof ViewGroup) {
                            settle((ViewGroup) param.thisObject);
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

    /** Ряд просит большую высоту у карточки. Детей здесь не растягиваем: иначе фон едет вверх, а текст остаётся внизу. */
    private static void grow(ViewGroup row) {
        int height = px(row, targetDp());
        if (height <= 0) {
            if (row.getTag(TAG) != null) {
                row.setTag(TAG, null);
                ViewGroup.LayoutParams lp = row.getLayoutParams();
                if (lp != null && lp.height > 0) {
                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    row.setLayoutParams(lp);
                }
            }
            return;
        }
        raise(row, "mRegularHeight", height);
        raise(row, "mEmphasizedHeight", height);
        row.setMinimumHeight(height);
        Object mark = row.getTag(TAG);
        if (mark instanceof Integer && ((Integer) mark).intValue() == height) {
            return;
        }
        ViewGroup.LayoutParams lp = row.getLayoutParams();
        if (lp == null) {
            return;
        }
        if (lp.height == height) {
            row.setTag(TAG, Integer.valueOf(height));
            return;
        }
        lp.height = height;
        row.setLayoutParams(lp);
        row.setTag(TAG, Integer.valueOf(height));
        ViewParent parent = row.getParent();
        while (parent instanceof View) {
            ((View) parent).requestLayout();
            String type = parent.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (type.contains("notification") || type.contains("expandable")) {
                break;
            }
            parent = parent.getParent();
        }
    }

    /** Дети заполняют ряд целиком, подпись по центру. Прошлый масштаб сбрасываем. */
    private static void settle(ViewGroup row) {
        int height = px(row, targetDp());
        int gap = px(row, gapDp());
        int count = row.getChildCount();
        int visible = 0;
        for (int i = 0; i < count; i++) {
            if (row.getChildAt(i).getVisibility() == View.VISIBLE) {
                visible++;
            }
        }
        int seen = 0;
        for (int i = 0; i < count; i++) {
            View child = row.getChildAt(i);
            child.setScaleX(1f);
            child.setScaleY(1f);
            child.setTranslationY(0f);
            if (!(child.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) {
                continue;
            }
            if (height <= 0) {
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
            int wantHeight = ViewGroup.LayoutParams.MATCH_PARENT;
            if (lp.height != wantHeight || lp.leftMargin != left || lp.rightMargin != right) {
                lp.height = wantHeight;
                lp.leftMargin = left;
                lp.rightMargin = right;
                child.setLayoutParams(lp);
            }
            if (child instanceof TextView) {
                TextView text = (TextView) child;
                text.setGravity(Gravity.CENTER);
                text.setMinHeight(0);
                int side = text.getPaddingLeft();
                if (side < px(row, 12)) {
                    side = px(row, 12);
                }
                int vert = px(row, 4);
                if (text.getPaddingTop() != vert || text.getPaddingBottom() != vert) {
                    text.setPadding(side, vert, side, vert);
                }
            }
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
            return 56;
        }
        if (mode >= 56) {
            return 50;
        }
        if (mode >= 48) {
            return 44;
        }
        return 0;
    }

    private static int gapDp() {
        int mode = minDp();
        if (mode >= 64) {
            return 10;
        }
        if (mode >= 56) {
            return 8;
        }
        if (mode >= 48) {
            return 6;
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
