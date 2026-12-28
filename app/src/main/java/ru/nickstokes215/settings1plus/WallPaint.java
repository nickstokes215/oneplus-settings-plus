package ru.nickstokes215.settings1plus;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * «Обои и стили» и AOD на Oxygen — не список настроек, поэтому карта Preference их не видит.
 * Прячем и переименовываем сами подписи, если текст совпал с пунктом карты.
 */
public final class WallPaint {

    private static boolean hooked;
    private static final ThreadLocal<Boolean> BUSY = new ThreadLocal<Boolean>();
    private static Object xprefs;
    private static long xprefsAt;

    private WallPaint() {
    }

    public static void install(ClassLoader loader) {
        if (hooked) {
            return;
        }
        hooked = true;
        try {
            XposedBridge.hookAllMethods(TextView.class, "setText", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (Boolean.TRUE.equals(BUSY.get()) || !(param.thisObject instanceof TextView)) {
                        return;
                    }
                    consider((TextView) param.thisObject);
                }
            });
            XposedBridge.hookAllMethods(TextView.class, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof TextView) {
                        consider((TextView) param.thisObject);
                    }
                }
            });
            XposedBridge.log("SettingsPlus: подписи обоев слушаются");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: подписи обоев " + t);
        }
    }

    private static void consider(TextView view) {
        if (Boolean.TRUE.equals(BUSY.get()) || view == null) {
            return;
        }
        CharSequence raw = view.getText();
        if (raw == null) {
            return;
        }
        String rawText = raw.toString().trim();
        if ("1".equals(pref("aod_en_title"))) {
            String folded = HomeOrder.norm(rawText);
            if (folded.equals(HomeOrder.norm("Всегда включенный дисплей"))
                    || folded.equals(HomeOrder.norm("Always-on display"))
                    || folded.equals(HomeOrder.norm("Always on Display"))) {
                if (!"Always on Display".contentEquals(raw)) {
                    try {
                        BUSY.set(Boolean.TRUE);
                        view.setText("Always on Display");
                    } catch (Throwable ignored) {
                    } finally {
                        BUSY.remove();
                    }
                }
                return;
            }
        }
        String key = HomeOrder.norm(rawText);
        if (key.length() == 0 || key.length() > 48) {
            return;
        }
        apply(view, "wallpaper", key);
        apply(view, "wall_aod", key);
    }

    private static void apply(TextView view, String section, String key) {
        SectionMap.Item[] items = SectionMap.items(section);
        for (int i = 0; i < items.length; i++) {
            SectionMap.Item item = items[i];
            if ("header".equals(item.kind)) {
                continue;
            }
            String stock = HomeOrder.norm(item.title);
            String custom = pref(SectionMap.titleKey(section, item.id));
            String shown = custom.length() > 0 ? HomeOrder.norm(custom) : "";
            boolean hit = key.equals(stock) || (shown.length() > 0 && key.equals(shown));
            if (!hit) {
                continue;
            }
            if ("1".equals(pref(SectionMap.hideKey(section, item.id)))) {
                view.setVisibility(View.GONE);
                hideRow(view);
                return;
            }
            if (custom.length() > 0 && !key.equals(shown)) {
                try {
                    BUSY.set(Boolean.TRUE);
                    view.setText(custom);
                } catch (Throwable ignored) {
                } finally {
                    BUSY.remove();
                }
            }
            return;
        }
    }

    /** Прячет короткую строку целиком, не всю карусель. */
    private static void hideRow(View view) {
        View parent = view.getParent() instanceof View ? (View) view.getParent() : null;
        int depth = 0;
        while (parent != null && depth < 3) {
            int height = parent.getHeight();
            if (height > 0 && height < dp(parent, 96) && parent instanceof ViewGroup
                    && ((ViewGroup) parent).getChildCount() <= 6) {
                parent.setVisibility(View.GONE);
            }
            parent = parent.getParent() instanceof View ? (View) parent.getParent() : null;
            depth++;
        }
    }

    private static int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }

    private static String pref(String key) {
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
            if (value instanceof String) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return "";
    }
}
