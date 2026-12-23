package ru.nickstokes215.settings1plus;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Прячет один из двух пунктов простоя. Какой именно — выбирается в модуле.
 * «1» и пусто — неактивный период. «idle» — пункт «при простое». «0» — оба на месте.
 */
public final class IdleDup {

    public static final String KEY = "hide_idle_dup";
    private static final int NONE = 0;
    private static final int IDLE = 1;
    private static final int PAUSE = 2;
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
                    "com.coui.appcompat.preference.COUISwitchWithDividerPreference",
                    "com.coui.appcompat.preference.COUIPreferenceCategory"
            };
            for (int i = 0; i < prefs.length; i++) {
                hookTitle(loader, prefs[i]);
                hookBind(loader, prefs[i]);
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
                    if (!want(kindOf(String.valueOf(param.args[0])))) {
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
            XposedBridge.hookAllMethods(clazz, "setSummary", hide);
        } catch (Throwable ignored) {
        }
    }

    private static void hookBind(ClassLoader loader, String className) {
        try {
            Class<?> clazz = Class.forName(className, false, loader);
            XposedBridge.hookAllMethods(clazz, "onBindViewHolder", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        int kind = kindOf(text(param.thisObject, "getTitle"));
                        if (kind == NONE) {
                            kind = kindOf(text(param.thisObject, "getSummary"));
                        }
                        if (!want(kind)) {
                            return;
                        }
                        View item = itemView(param.args);
                        Object pref = param.thisObject;
                        if (item == null) {
                            return;
                        }
                        item.post(() -> {
                            gone(item);
                            try {
                                Object visible = pref.getClass().getMethod("isVisible").invoke(pref);
                                if (!Boolean.FALSE.equals(visible)) {
                                    pref.getClass().getMethod("setVisible", boolean.class)
                                            .invoke(pref, Boolean.FALSE);
                                }
                            } catch (Throwable ignored) {
                            }
                        });
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static String text(Object host, String method) {
        try {
            Object value = host.getClass().getMethod(method).invoke(host);
            return value == null ? "" : String.valueOf(value);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static View itemView(Object[] args) {
        if (args == null || args.length == 0 || args[0] == null) {
            return null;
        }
        Class<?> cursor = args[0].getClass();
        while (cursor != null) {
            try {
                java.lang.reflect.Field field = cursor.getDeclaredField("itemView");
                field.setAccessible(true);
                Object value = field.get(args[0]);
                if (value instanceof View) {
                    return (View) value;
                }
            } catch (Throwable ignored) {
            }
            cursor = cursor.getSuperclass();
        }
        return null;
    }

    private static void hideRow(TextView view) {
        try {
            if (!want(kindOf(view.getText()))) {
                return;
            }
            View row = item(view);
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
        if (((Integer) param.args[0]).intValue() != View.VISIBLE) {
            return;
        }
        View view = (View) param.thisObject;
        if (!(view instanceof TextView) || !want(kindOf(((TextView) view).getText()))) {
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

    private static int kindOf(CharSequence raw) {
        if (raw == null) {
            return NONE;
        }
        String text = raw.toString().replace('\n', ' ').toLowerCase(java.util.Locale.ROOT);
        if (text.length() == 0 || text.length() > 180) {
            return NONE;
        }
        boolean idle = text.contains("при простое");
        boolean pause = text.contains("неактивн")
                || text.contains("неиспользуем")
                || text.contains("не использует")
                || text.contains("pause app")
                || text.contains("if unused")
                || text.contains("unused app")
                || text.contains("hibernat");
        if (idle && !pause) {
            return IDLE;
        }
        if (pause && !idle) {
            return PAUSE;
        }
        return NONE;
    }

    /** «1» — прятать неактивный период, как раньше. «idle» — прятать «при простое». */
    private static boolean want(int kind) {
        if (kind == NONE) {
            return false;
        }
        String mode = mode();
        if ("0".equals(mode)) {
            return false;
        }
        if ("idle".equals(mode)) {
            return kind == IDLE;
        }
        return kind == PAUSE;
    }

    private static View item(View view) {
        View row = view;
        int guard = 0;
        while (guard < 6 && row.getParent() instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) row.getParent();
            String name = parent.getClass().getName();
            if (name.contains("Recycler") || name.contains("ListView") || name.contains("Scroll")
                    || name.contains("ViewPager")) {
                break;
            }
            if (row.getHeight() == 0 && guard >= 3) {
                break;
            }
            if (parent.getHeight() > 0 && row.getHeight() > 0
                    && parent.getHeight() > row.getHeight() * 3
                    && parent.getChildCount() > 2) {
                break;
            }
            row = parent;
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
