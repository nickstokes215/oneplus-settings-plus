package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Убирает кнопку «Все» и меняет размер подписей у кнопок умной боковой панели. */
public final class SideAll {

    private static final java.util.WeakHashMap<TextView, Float> BASE = new java.util.WeakHashMap<TextView, Float>();
    private static int cachedPct = 100;
    private static long cachedAt;

    private SideAll() {
    }

    public static void install(ClassLoader loader) {
        try {
            XposedBridge.hookAllMethods(TextView.class, "setText", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof TextView) {
                        TextView view = (TextView) param.thisObject;
                        hideIfAll(view);
                        schedule(view);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        try {
            XposedBridge.hookAllMethods(TextView.class, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof TextView) {
                        TextView view = (TextView) param.thisObject;
                        hideIfAll(view);
                        schedule(view);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        try {
            Class<?> viewClass = XposedHelpers.findClass("android.view.View", loader);
            XposedBridge.hookAllMethods(viewClass, "onLayout", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof TextView) {
                        scaleLabel((TextView) param.thisObject);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        XposedBridge.log((String) "SettingsPlus: боковая панель");
    }

    /** Текст часто ставят раньше, чем у ячейки есть ширина. Повтор после раскладки ловит все кнопки, не только первую. */
    private static void schedule(TextView view) {
        view.post(new Runnable() {
            @Override
            public void run() {
                scaleLabel(view);
                if (view.getWidth() == 0) {
                    view.post(new Runnable() {
                        @Override
                        public void run() {
                            scaleLabel(view);
                        }
                    });
                }
            }
        });
    }

    /** Подпись рядом со значком. Исходный размер запоминается, чтобы шкала не сжималась повторно. */
    private static void scaleLabel(TextView view) {
        if (!labelCell(view)) {
            return;
        }
        int pct = percent(view.getContext());
        Float known = BASE.get(view);
        float base = known != null ? known.floatValue() : view.getTextSize();
        if (known == null && base > 0f) {
            BASE.put(view, Float.valueOf(base));
        }
        if (base <= 0f) {
            return;
        }
        float next = base * pct / 100f;
        if (Math.abs(view.getTextSize() - next) < 0.4f) {
            return;
        }
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, next);
    }

    private static boolean labelCell(TextView view) {
        CharSequence text = view.getText();
        if (text == null) {
            return false;
        }
        String value = text.toString().trim();
        if (value.length() == 0 || value.length() > 48) {
            return false;
        }
        String lower = value.toLowerCase(java.util.Locale.ROOT);
        if ("изменить".equals(lower) || "edit".equals(lower) || "готово".equals(lower) || "done".equals(lower)) {
            return false;
        }
        int width = view.getWidth();
        if (width <= 0 && view.getParent() instanceof View) {
            width = ((View) view.getParent()).getWidth();
        }
        if (width > 0) {
            int screen = view.getResources().getDisplayMetrics().widthPixels;
            return width < screen / 2;
        }
        ViewParent parent = view.getParent();
        if (parent instanceof ViewGroup && hasIcon((ViewGroup) parent, 0)) {
            return true;
        }
        if (parent != null && parent.getParent() instanceof ViewGroup) {
            ViewGroup up = (ViewGroup) parent.getParent();
            if (up.getChildCount() <= 6 && hasIcon(up, 0)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasIcon(ViewGroup group, int depth) {
        if (group.getChildCount() > 8) {
            return false;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof android.widget.ImageView) {
                return true;
            }
            if (depth < 2 && child instanceof ViewGroup && hasIcon((ViewGroup) child, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    private static int percent(Context context) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - cachedAt < 1000L) {
            return cachedPct;
        }
        int pct = 100;
        String value = read(context, "side_label_pct");
        if (value != null && value.length() > 0) {
            try {
                pct = Integer.parseInt(value.trim());
            } catch (Throwable ignored) {
            }
        }
        if (pct < 60 || pct > 140) {
            pct = 100;
        }
        cachedPct = pct;
        cachedAt = now;
        return pct;
    }

    private static void hideIfAll(TextView view) {
        if (!allLabel(view.getText()) || !hideOn(view.getContext())) {
            return;
        }
        view.post(new Runnable() {
            @Override
            public void run() {
                if (!allLabel(view.getText()) || !view.isAttachedToWindow()) {
                    return;
                }
                View cell = climb(view);
                cell.setVisibility(View.GONE);
                ViewGroup.LayoutParams lp = cell.getLayoutParams();
                if (lp != null) {
                    lp.width = 0;
                    lp.height = 0;
                    cell.setLayoutParams(lp);
                }
            }
        });
    }

    private static View climb(View start) {
        View cell = start;
        ViewParent parent = start.getParent();
        for (int i = 0; i < 3 && parent instanceof View; i++) {
            View next = (View) parent;
            if (next.getId() == android.R.id.content) {
                break;
            }
            String name = next.getClass().getName();
            if (name.contains("RecyclerView") || name.contains("Scroll") || name.contains("Panel")
                    || name.contains("Window") || name.contains("Decor")) {
                break;
            }
            cell = next;
            parent = next.getParent();
        }
        return cell;
    }

    private static boolean allLabel(CharSequence text) {
        if (text == null) {
            return false;
        }
        String value = text.toString().trim().toLowerCase(java.util.Locale.ROOT);
        return "все".equals(value) || "all".equals(value) || "全部".equals(value);
    }

    private static boolean hideOn(Context context) {
        String value = read(context, "side_all_hide");
        return value == null || value.length() == 0 || !"0".equals(value);
    }

    private static String read(Context context, String key) {
        if (context != null) {
            try {
                Bundle bundle = context.getContentResolver().call(
                        Uri.parse("content://ru.nickstokes215.settings1plus.prefs"), "get", key, null);
                if (bundle != null) {
                    String value = bundle.getString(key);
                    if (value != null && value.length() > 0) {
                        return value;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            Class<?> clazz = XposedHelpers.findClass("de.robv.android.xposed.XSharedPreferences", null);
            Object prefs = XposedHelpers.newInstance(clazz, "ru.nickstokes215.settings1plus", "targets");
            try {
                XposedHelpers.callMethod(prefs, "reload");
            } catch (Throwable ignored) {
            }
            Object value = XposedHelpers.callMethod(prefs, "getString", key, "");
            if (value instanceof String && ((String) value).length() > 0) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
