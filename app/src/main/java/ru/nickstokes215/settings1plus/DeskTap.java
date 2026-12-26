package ru.nickstokes215.settings1plus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;

import java.lang.reflect.Method;
import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Двойное нажатие по пустому рабочему столу открывает недавние.
 * Пока тумблер выключен, штатная блокировка экрана этим жестом не трогается.
 * Лаунчер сам недавние не открывает: он шлёт явный вызов в Интерфейс.
 */
public final class DeskTap {

    public static final String ACTION = "ru.nickstokes215.settings1plus.RECENTS";
    private static boolean uiHooked;
    private static boolean launcherHooked;
    private static boolean receiverOn;
    private static long lastFire;
    private static long lastDown;
    private static float lastX;
    private static float lastY;
    private static Object xprefs;
    private static long xprefsAt;

    private DeskTap() {
    }

    public static void installSystemUi(ClassLoader loader) {
        if (uiHooked) {
            return;
        }
        uiHooked = true;
        try {
            Class<?> app = XposedHelpers.findClass("android.app.Application", loader);
            XposedBridge.hookAllMethods(app, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    listen((Context) param.thisObject);
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: недавние " + t);
        }
    }

    public static void installLauncher(ClassLoader loader) {
        if (launcherHooked) {
            return;
        }
        launcherHooked = true;
        String[] listeners = {
                "com.android.launcher3.touch.WorkspaceTouchListener",
                "com.android.launcher3.Workspace",
                "com.oplus.launcher.Workspace",
                "com.android.launcher.Workspace",
                "com.android.launcher3.OplusWorkspace",
                "com.android.launcher3.Launcher",
                "com.oplus.launcher.Launcher",
                "com.android.launcher.Launcher"
        };
        int hooked = 0;
        for (int i = 0; i < listeners.length; i++) {
            hooked += hookDoubles(loader, listeners[i]);
        }
        hooked += hookTouch(loader, "com.android.launcher3.Workspace");
        hooked += hookTouch(loader, "com.android.launcher3.OplusWorkspace");
        hooked += hookTouch(loader, "com.oplus.launcher.Workspace");
        hooked += hookTouch(loader, "com.android.launcher.Workspace");
        try {
            XposedBridge.hookAllMethods(View.class, "onTouchEvent", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof View)) {
                        return;
                    }
                    String name = param.thisObject.getClass().getName();
                    if (!name.endsWith("Workspace") && !name.contains(".Workspace")) {
                        return;
                    }
                    noteTap(param);
                }
            });
            hooked++;
        } catch (Throwable ignored) {
        }
        XposedBridge.log("SettingsPlus: двойной тап, хуков " + hooked);
    }

    private static int hookDoubles(ClassLoader loader, String className) {
        Class<?> clazz = find(loader, className);
        if (clazz == null) {
            return 0;
        }
        int count = 0;
        Method[] methods = clazz.getDeclaredMethods();
        for (int i = 0; i < methods.length; i++) {
            String name = methods[i].getName().toLowerCase(Locale.ROOT);
            if (!name.contains("doubletap") && !name.contains("double_tap")) {
                continue;
            }
            try {
                XposedBridge.hookMethod(methods[i], new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!"1".equals(flag("desk_recents", "0"))) {
                            return;
                        }
                        // Пропускаем штатную блокировку и открываем недавние один раз.
                        if (param.method instanceof Method
                                && ((Method) param.method).getReturnType() == boolean.class) {
                            param.setResult(Boolean.TRUE);
                        } else {
                            param.setResult(null);
                        }
                        fire(contextOf(param.thisObject));
                    }
                });
                count++;
            } catch (Throwable ignored) {
            }
        }
        return count;
    }

    private static Class<?> find(ClassLoader loader, String className) {
        try {
            return XposedHelpers.findClass(className, loader);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int hookTouch(ClassLoader loader, String className) {
        Class<?> clazz = find(loader, className);
        if (clazz == null) {
            return 0;
        }
        try {
            XposedBridge.hookAllMethods(clazz, "onTouchEvent", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!"1".equals(flag("desk_recents", "0"))) {
                        return;
                    }
                    noteTap(param);
                }
            });
            return 1;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static void noteTap(XC_MethodHook.MethodHookParam param) {
        if (!"1".equals(flag("desk_recents", "0"))) {
            return;
        }
        if (param.args == null || param.args.length == 0 || !(param.args[0] instanceof MotionEvent)) {
            return;
        }
        if (!(param.thisObject instanceof View)) {
            return;
        }
        MotionEvent event = (MotionEvent) param.args[0];
        if (event.getActionMasked() != MotionEvent.ACTION_DOWN) {
            return;
        }
        long now = event.getEventTime();
        float x = event.getX();
        float y = event.getY();
        float dx = x - lastX;
        float dy = y - lastY;
        if (now - lastDown < 320L && dx * dx + dy * dy < 70f * 70f) {
            lastDown = 0L;
            fire(((View) param.thisObject).getContext());
            return;
        }
        lastDown = now;
        lastX = x;
        lastY = y;
    }

    private static void fire(Context context) {
        if (context == null) {
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastFire < 700L) {
            return;
        }
        lastFire = now;
        try {
            Intent intent = new Intent(ACTION);
            intent.setPackage("com.android.systemui");
            context.sendBroadcast(intent);
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: вызов недавних " + t);
        }
    }

    private static void listen(Context context) {
        if (receiverOn || context == null) {
            return;
        }
        final Context app = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                open(ctx);
            }
        };
        try {
            IntentFilter filter = new IntentFilter(ACTION);
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                app.registerReceiver(receiver, filter);
            }
            receiverOn = true;
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: приёмник недавних " + t);
        }
    }

    private static void open(Context ctx) {
        try {
            Object bar = ctx.getSystemService("statusbar");
            if (bar != null) {
                bar.getClass().getMethod("toggleRecentApps").invoke(bar);
                return;
            }
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: toggleRecentApps " + t);
        }
    }

    private static Context contextOf(Object host) {
        if (host instanceof Context) {
            return (Context) host;
        }
        if (host instanceof View) {
            return ((View) host).getContext();
        }
        if (host == null) {
            return null;
        }
        String[] fields = {"mLauncher", "mContext", "launcher"};
        for (int i = 0; i < fields.length; i++) {
            try {
                Object value = XposedHelpers.getObjectField(host, fields[i]);
                if (value instanceof Context) {
                    return (Context) value;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static String flag(String key, String fallback) {
        String live = PrefsBus.peek(key);
        if (live != null && live.length() > 0) {
            return live;
        }
        try {
            long now = android.os.SystemClock.uptimeMillis();
            if (xprefs == null || now - xprefsAt > 500L) {
                xprefsAt = now;
                Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
                xprefs = clazz.getConstructor(String.class, String.class)
                        .newInstance("ru.nickstokes215.settings1plus", "targets");
                try {
                    clazz.getMethod("reload").invoke(xprefs);
                } catch (Throwable ignored) {
                }
            } else {
                try {
                    xprefs.getClass().getMethod("reload").invoke(xprefs);
                } catch (Throwable ignored) {
                }
            }
            Object value = xprefs.getClass().getMethod("getString", String.class, String.class)
                    .invoke(xprefs, key, null);
            if (value instanceof String && ((String) value).length() > 0) {
                return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }
}
