package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Убирает кнопку «Все» внизу умной боковой панели. */
public final class SideAll {

    private SideAll() {
    }

    public static void install(ClassLoader loader) {
        try {
            XposedBridge.hookAllMethods(TextView.class, "setText", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof TextView) {
                        hideIfAll((TextView) param.thisObject);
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
                        hideIfAll((TextView) param.thisObject);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        XposedBridge.log((String) "SettingsPlus: боковая панель без «Все»");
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
