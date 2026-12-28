package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Долгое удержание «Недавние» и двойное нажатие «Домой».
 * Пока действие не выбрано, кнопки работают как в системе.
 */
public final class NavKeys {

    private static final int HOME = 3;
    private static final int RECENTS = 187;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean hooked;
    private static int homeTaps;
    private static Runnable homeWait;
    private static Method homeMethod;
    private static Object homeView;

    private NavKeys() {
    }

    public static void install(ClassLoader loader) {
        if (hooked) {
            return;
        }
        String[] names = {
                "com.android.systemui.navigationbar.views.buttons.KeyButtonView",
                "com.android.systemui.statusbar.phone.ButtonDispatcher",
                "com.oplus.systemui.navigationbar.buttons.KeyButtonView"
        };
        boolean any = false;
        for (int i = 0; i < names.length; i++) {
            any = hookOne(loader, names[i]) || any;
        }
        if (any) {
            hooked = true;
            XposedBridge.log("SettingsPlus: кнопки навигации слушаются");
        }
    }

    private static boolean hookOne(ClassLoader loader, String name) {
        try {
            Class<?> clazz = Class.forName(name, false, loader);
            if (android.view.View.class.isAssignableFrom(clazz)) {
                XposedBridge.hookAllMethods(clazz, "performClick", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        onClick(param);
                    }
                });
                XposedBridge.hookAllMethods(clazz, "performLongClick", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        onLong(param);
                    }
                });
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void onClick(XC_MethodHook.MethodHookParam param) {
        int code = codeOf(param.thisObject);
        if (code != HOME) {
            return;
        }
        String act = flag("nav_home2", "none");
        if ("none".equals(act) || !(param.thisObject instanceof View)) {
            return;
        }
        param.setResult(Boolean.TRUE);
        homeTaps++;
        homeMethod = (Method) param.method;
        homeView = param.thisObject;
        if (homeWait != null) {
            MAIN.removeCallbacks(homeWait);
        }
        final String chosen = act;
        homeWait = new Runnable() {
            @Override
            public void run() {
                int taps = homeTaps;
                homeTaps = 0;
                if (taps >= 2) {
                    NavKeys.run(chosen, (View) homeView);
                    return;
                }
                try {
                    if (homeMethod != null && homeView != null) {
                        XposedBridge.invokeOriginalMethod(homeMethod, homeView, new Object[0]);
                    }
                } catch (Throwable ignored) {
                }
            }
        };
        MAIN.postDelayed(homeWait, 280L);
    }

    private static void onLong(XC_MethodHook.MethodHookParam param) {
        int code = codeOf(param.thisObject);
        if (code != RECENTS || !(param.thisObject instanceof View)) {
            return;
        }
        String act = flag("nav_recent", "none");
        if ("none".equals(act)) {
            return;
        }
        param.setResult(Boolean.TRUE);
        run(act, (View) param.thisObject);
    }

    private static int codeOf(Object view) {
        if (view == null) {
            return 0;
        }
        try {
            Object code = view.getClass().getMethod("getCode").invoke(view);
            if (code instanceof Integer) {
                return ((Integer) code).intValue();
            }
        } catch (Throwable ignored) {
        }
        try {
            return view.getClass().getField("mCode").getInt(view);
        } catch (Throwable ignored) {
        }
        if (view instanceof View) {
            CharSequence desc = ((View) view).getContentDescription();
            String d = desc == null ? "" : desc.toString().toLowerCase(java.util.Locale.ROOT);
            if (d.contains("home") || d.contains("домой") || d.contains("главн")) {
                return HOME;
            }
            if (d.contains("recent") || d.contains("недавн") || d.contains("обзор")) {
                return RECENTS;
            }
        }
        return 0;
    }

    private static void recents(Context ctx) {
        try {
            Object bar = ctx.getSystemService("statusbar");
            if (bar != null) {
                bar.getClass().getMethod("toggleRecentApps").invoke(bar);
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            Class<?> dep = Class.forName("com.android.systemui.Dependency");
            Class<?> queueClass = Class.forName("com.android.systemui.statusbar.CommandQueue");
            Object queue = dep.getMethod("get", Class.class).invoke(null, queueClass);
            if (queue != null) {
                queue.getClass().getMethod("toggleRecentApps").invoke(queue);
            }
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: недавние " + t.getClass().getSimpleName());
        }
    }

    private static String flag(String key, String fallback) {
        return LiveFlag.get(key, fallback);
    }

    private static void run(String act, View view) {
        Context ctx = view.getContext();
        if (ctx == null) {
            return;
        }
        try {
            if ("shade".equals(act)) {
                panel(ctx, false);
            } else if ("qs".equals(act)) {
                panel(ctx, true);
            } else if ("power".equals(act)) {
                power(ctx);
            } else if ("settings".equals(act)) {
                Intent intent = new Intent(android.provider.Settings.ACTION_SETTINGS);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(intent);
            } else if ("camera".equals(act)) {
                Intent intent = new Intent("android.media.action.STILL_IMAGE_CAMERA");
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(intent);
            } else if ("sleep".equals(act)) {
                Object pm = ctx.getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    pm.getClass().getMethod("goToSleep", long.class).invoke(pm, SystemClock.uptimeMillis());
                }
            } else if ("recents".equals(act)) {
                recents(ctx);
            }
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: кнопка навигации " + t.getClass().getSimpleName());
        }
    }

    private static void panel(Context ctx, boolean qs) throws Exception {
        Object bar = ctx.getSystemService("statusbar");
        if (bar == null) {
            return;
        }
        String method = qs ? "expandSettingsPanel" : "expandNotificationsPanel";
        bar.getClass().getMethod(method).invoke(bar);
    }

    private static void power(Context ctx) throws Exception {
        Class<?> dep = Class.forName("com.android.systemui.Dependency");
        String[] types = {
                "com.android.systemui.statusbar.CommandQueue",
                "com.android.systemui.statusbar.policy.GlobalActions"
        };
        for (int i = 0; i < types.length; i++) {
            try {
                Class<?> clazz = Class.forName(types[i]);
                Object obj = dep.getMethod("get", Class.class).invoke(null, clazz);
                if (obj == null) {
                    continue;
                }
                String[] methods = {"showGlobalActions", "handleShowGlobalActions", "showDialog"};
                for (int m = 0; m < methods.length; m++) {
                    try {
                        obj.getClass().getMethod(methods[m]).invoke(obj);
                        return;
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        panel(ctx, true);
    }
}
