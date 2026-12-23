package ru.nickstokes215.settings1plus;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Прячет повтор простоя в разрешениях.
 * «Остановить работу приложения при простое» на странице приложения не трогает.
 */
public final class IdleDup {

    public static final String KEY = "hide_idle_dup";
    private static boolean hooked;
    private static final ThreadLocal<Boolean> BUSY = new ThreadLocal<Boolean>();

    private IdleDup() {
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
                    if (param.thisObject instanceof TextView) {
                        hideRow((TextView) param.thisObject);
                    }
                }
            });
            XposedBridge.hookAllMethods(View.class, "setVisibility", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    keepHidden(param);
                }
            });
            XposedBridge.hookAllMethods(View.class, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof TextView) {
                        hideRow((TextView) param.thisObject);
                    }
                }
            });
            String[] prefs = {
                    "androidx.preference.Preference",
                    "android.support.v7.preference.Preference",
                    "android.preference.Preference",
                    "com.coui.appcompat.preference.COUIPreference",
                    "com.coui.appcompat.preference.COUISwitchPreference",
                    "com.coui.appcompat.preference.COUIJumpPreference",
                    "com.coui.appcompat.preference.COUIMenuPreference",
                    "com.coui.appcompat.preference.COUISwitchWithDividerPreference"
            };
            for (int i = 0; i < prefs.length; i++) {
                hookTitle(loader, prefs[i]);
            }
        } catch (Throwable t) {
            XposedBridge.log((String) ("SettingsPlus: повтор простоя: " + t));
        }
    }

    private static void hookTitle(ClassLoader loader, String className) {
        try {
            Class<?> clazz = Class.forName(className, false, loader);
            XC_MethodHook hide = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if ("0".equals(mode()) || param.args == null || param.args.length == 0) {
                        return;
                    }
                    if (!dup(String.valueOf(param.args[0]))) {
                        return;
                    }
                    try {
                        param.thisObject.getClass().getMethod("setVisible", boolean.class)
                                .invoke(param.thisObject, Boolean.FALSE);
                    } catch (Throwable ignored) {
                    }
                }
            };
            XposedBridge.hookAllMethods(clazz, "setTitle", hide);
        } catch (Throwable ignored) {
        }
    }

    private static void hideRow(TextView view) {
        try {
            if ("0".equals(mode())) {
                return;
            }
            View row = row(view);
            String all = textOf(row).toLowerCase(java.util.Locale.ROOT);
            if (!dup(all)) {
                return;
            }
            gone(row);
            row.post(() -> gone(row));
        } catch (Throwable ignored) {
        }
    }

    private static void keepHidden(XC_MethodHook.MethodHookParam param) {
        if (Boolean.TRUE.equals(BUSY.get()) || !(param.thisObject instanceof View)) {
            return;
        }
        if (param.args == null || param.args.length == 0 || !(param.args[0] instanceof Integer)) {
            return;
        }
        if (((Integer) param.args[0]).intValue() != View.VISIBLE || "0".equals(mode())) {
            return;
        }
        View view = (View) param.thisObject;
        View row = row(view);
        String all = textOf(row).toLowerCase(java.util.Locale.ROOT);
        if (!dup(all)) {
            return;
        }
        param.args[0] = Integer.valueOf(View.GONE);
    }

    private static void gone(View row) {
        BUSY.set(Boolean.TRUE);
        try {
            row.setVisibility(View.GONE);
            ViewGroup.LayoutParams lp = row.getLayoutParams();
            if (lp != null && lp.height != 0) {
                lp.height = 0;
                row.setLayoutParams(lp);
            }
        } catch (Throwable ignored) {
        } finally {
            BUSY.set(Boolean.FALSE);
        }
    }

    private static String textOf(View view) {
        StringBuilder out = new StringBuilder();
        collect(view, out, 0);
        return out.toString();
    }

    private static void collect(View view, StringBuilder out, int depth) {
        if (view == null || depth > 6 || out.length() > 240) {
            return;
        }
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null) {
                out.append(text).append(' ');
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            int count = Math.min(group.getChildCount(), 8);
            for (int i = 0; i < count; i++) {
                collect(group.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static boolean dup(CharSequence raw) {
        if (raw == null || "0".equals(mode())) {
            return false;
        }
        String text = raw.toString().replace('\n', ' ').toLowerCase(java.util.Locale.ROOT);
        if (text.length() == 0 || text.length() > 240 || text.contains("при простое")) {
            return false;
        }
        return text.contains("неиспользуем")
                || text.contains("не использует")
                || text.contains("неактивн")
                || text.contains("pause app activity")
                || text.contains("if unused")
                || text.contains("unused app")
                || text.contains("hibernat");
    }

    private static View row(View view) {
        View row = view;
        View parent = view.getParent() instanceof View ? (View) view.getParent() : null;
        int guard = 0;
        while (parent instanceof ViewGroup && guard < 8) {
            String name = parent.getClass().getName();
            if (name.contains("RecyclerView") || name.contains("ListView") || name.contains("ScrollView")) {
                break;
            }
            row = parent;
            parent = parent.getParent() instanceof View ? (View) parent.getParent() : null;
            guard++;
        }
        return row;
    }

    private static long readAt;
    private static String cached = "1";

    private static String mode() {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - readAt < 1500L) {
            return cached;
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
            cached = value instanceof String ? (String) value : "1";
        } catch (Throwable ignored) {
            cached = "1";
        }
        return cached;
    }
}
