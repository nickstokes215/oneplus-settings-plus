package ru.nickstokes215.settings1plus;

import android.content.res.Resources;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Высота кнопок действий в шторке. Её задаёт ряд
 * {@code NotificationActionListLayout} размером из ресурсов, а не отступ текста.
 * Поэтому слушаем измерение ряда и сами размеры, а не кнопку после раскладки.
 */
public final class ActionSize {

    private static final Map<Integer, Integer> DIMEN = new HashMap<Integer, Integer>();
    private static boolean loggedHit = false;

    private ActionSize() {
    }

    public static void install(ClassLoader loader) {
        hookDimens(loader);
        String[] names = new String[] {
                "com.android.internal.widget.NotificationActionListLayout",
                "com.oplus.systemui.statusbar.notification.row.OplusNotificationActionListLayout",
                "com.oplus.systemui.notification.row.OplusNotificationActionListLayout",
                "com.oplusos.systemui.notification.row.OplusNotificationActionListLayout"
        };
        int hooked = 0;
        for (String name : names) {
            if (hookList(loader, name)) {
                hooked++;
            }
        }
        hookById(loader);
        XposedBridge.log("SettingsPlus: ряды кнопок уведомлений, классов " + hooked);
    }

    private static void hookDimens(ClassLoader loader) {
        try {
            Class<?> resources = XposedHelpers.findClass("android.content.res.Resources", loader);
            XC_MethodHook hook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof Resources) || param.args == null || param.args.length < 1) {
                            return;
                        }
                        if (!(param.args[0] instanceof Integer)) {
                            return;
                        }
                        int want = minPx((Resources) param.thisObject);
                        if (want <= 0) {
                            return;
                        }
                        int kind = kind((Resources) param.thisObject, ((Integer) param.args[0]).intValue());
                        if (kind == 0) {
                            return;
                        }
                        if (param.getResult() instanceof Integer) {
                            int now = ((Integer) param.getResult()).intValue();
                            if (now < want) {
                                param.setResult(Integer.valueOf(want));
                                note();
                            }
                        } else if (param.getResult() instanceof Float) {
                            float now = ((Float) param.getResult()).floatValue();
                            if (now < want) {
                                param.setResult(Float.valueOf(want));
                                note();
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            };
            XposedBridge.hookAllMethods(resources, "getDimensionPixelSize", hook);
            XposedBridge.hookAllMethods(resources, "getDimension", hook);
            XposedBridge.hookAllMethods(resources, "getDimensionPixelOffset", hook);
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: размеры кнопок уведомлений не хукаются");
            XposedBridge.log(t);
        }
    }

    private static boolean hookList(ClassLoader loader, String name) {
        try {
            Class<?> clazz = XposedHelpers.findClass(name, loader);
            XposedBridge.hookAllMethods(clazz, "onMeasure", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    forceSpec(param);
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof ViewGroup) {
                        liftChildren((ViewGroup) param.thisObject);
                    }
                }
            });
            XposedBridge.log("SettingsPlus: ряд кнопок «" + name + "»");
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Если ряд называется иначе, ловим его по id actions. */
    private static void hookById(ClassLoader loader) {
        try {
            Class<?> group = XposedHelpers.findClass("android.widget.LinearLayout", loader);
            XposedBridge.hookAllMethods(group, "onMeasure", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof View)) {
                        return;
                    }
                    if (!actionId((View) param.thisObject)) {
                        return;
                    }
                    forceSpec(param);
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof ViewGroup && actionId((View) param.thisObject)) {
                        liftChildren((ViewGroup) param.thisObject);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: ряд кнопок по id не хукается");
            XposedBridge.log(t);
        }
    }

    private static void forceSpec(XC_MethodHook.MethodHookParam param) {
        if (!(param.thisObject instanceof View) || param.args == null || param.args.length < 2) {
            return;
        }
        View view = (View) param.thisObject;
        int want = minPx(view.getResources());
        if (want <= 0 || !(param.args[1] instanceof Integer)) {
            return;
        }
        raise(view, "mRegularHeight", want);
        raise(view, "mEmphasizedHeight", want);
        int spec = ((Integer) param.args[1]).intValue();
        int size = View.MeasureSpec.getSize(spec);
        int mode = View.MeasureSpec.getMode(spec);
        if (mode == View.MeasureSpec.UNSPECIFIED || size < want) {
            param.args[1] = Integer.valueOf(View.MeasureSpec.makeMeasureSpec(want, View.MeasureSpec.EXACTLY));
            view.setMinimumHeight(want);
            note();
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
            int now = found.getInt(view);
            if (now < want) {
                found.setInt(view, want);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void liftChildren(ViewGroup group) {
        int want = minPx(group.getResources());
        if (want <= 0) {
            return;
        }
        if (group.getMinimumHeight() < want) {
            group.setMinimumHeight(want);
        }
        ViewGroup.LayoutParams own = group.getLayoutParams();
        if (own != null && own.height > 0 && own.height < want) {
            own.height = want;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == null) {
                continue;
            }
            if (child.getMinimumHeight() < want) {
                child.setMinimumHeight(want);
            }
            if (child instanceof TextView) {
                TextView text = (TextView) child;
                if (text.getMinHeight() < want) {
                    text.setMinHeight(want);
                }
            }
            ViewGroup.LayoutParams lp = child.getLayoutParams();
            if (lp != null && lp.height > 0 && lp.height < want) {
                lp.height = want;
            }
        }
    }

    private static boolean actionId(View view) {
        String id = entry(view);
        return "actions".equals(id) || "actions_container".equals(id) || "actions_container_layout".equals(id);
    }

    private static int kind(Resources resources, int id) {
        if (id == 0) {
            return 0;
        }
        Integer cached = DIMEN.get(Integer.valueOf(id));
        if (cached != null) {
            return cached.intValue();
        }
        int kind = 0;
        try {
            String name = resources.getResourceEntryName(id);
            if (name != null) {
                String plain = name.toLowerCase(java.util.Locale.ROOT);
                if (plain.contains("notification_action") && plain.contains("height")) {
                    kind = 1;
                }
            }
        } catch (Throwable ignored) {
        }
        if (DIMEN.size() > 256) {
            DIMEN.clear();
        }
        DIMEN.put(Integer.valueOf(id), Integer.valueOf(kind));
        return kind;
    }

    private static String entry(View view) {
        try {
            int id = view.getId();
            if (id == View.NO_ID || id == 0) {
                return "";
            }
            return view.getResources().getResourceEntryName(id);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static int minPx(Resources resources) {
        int dp = minDp();
        if (dp <= 0 || resources == null) {
            return 0;
        }
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, resources.getDisplayMetrics()));
    }

    private static int minDp() {
        String raw = flag("ntf_action_dp", "48");
        try {
            return Integer.parseInt(raw.trim());
        } catch (Throwable ignored) {
            return 48;
        }
    }

    private static void note() {
        if (loggedHit) {
            return;
        }
        loggedHit = true;
        XposedBridge.log("SettingsPlus: высота кнопок уведомлений применена");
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
