package ru.nickstokes215.settings1plus;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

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
    private static long lastUp;
    private static float lastUpX;
    private static float lastUpY;
    private static float downX;
    private static float downY;
    private static boolean dragged;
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
        try {
            XposedBridge.hookAllMethods(Activity.class, "dispatchTouchEvent", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof Activity) || param.args == null
                            || param.args.length == 0 || !(param.args[0] instanceof MotionEvent)) {
                        return;
                    }
                    watch((Activity) param.thisObject, (MotionEvent) param.args[0]);
                }
            });
            XposedBridge.log("SettingsPlus: двойной тап смотрит весь рабочий стол");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: двойной тап " + t);
        }
        String[] listeners = {
                "com.android.launcher3.touch.WorkspaceTouchListener",
                "com.android.launcher3.Launcher",
                "com.android.launcher.Launcher",
                "com.oplus.launcher.Launcher"
        };
        for (int i = 0; i < listeners.length; i++) {
            hookDoubles(loader, listeners[i]);
        }
    }

    /** Пустое место любой страницы стола. Меню приложений, папка, значок, виджет и док не считаются. */
    private static void watch(Activity activity, MotionEvent event) {
        if (!"1".equals(readPref(activity, "desk_recents"))) {
            return;
        }
        String cls = activity.getClass().getName();
        if (cls.contains("Settings") || cls.contains("Search")) {
            return;
        }
        if (!(cls.endsWith("Launcher") || cls.contains(".Launcher"))) {
            return;
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            dragged = false;
            downX = event.getRawX();
            downY = event.getRawY();
            return;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            float mx = event.getRawX() - downX;
            float my = event.getRawY() - downY;
            if (mx * mx + my * my > 48f * 48f) {
                dragged = true;
            }
            return;
        }
        if (action != MotionEvent.ACTION_UP || dragged) {
            return;
        }
        long now = event.getEventTime();
        float x = event.getRawX();
        float y = event.getRawY();
        float dx = x - lastUpX;
        float dy = y - lastUpY;
        boolean second = lastUp > 0 && now - lastUp < 340L && dx * dx + dy * dy < 90f * 90f;
        lastUp = now;
        lastUpX = x;
        lastUpY = y;
        if (!second) {
            return;
        }
        lastUp = 0L;
        if (overlayOpen(activity) || !emptySpot(activity, x, y)) {
            return;
        }
        fire(activity);
    }

    private static boolean overlayOpen(Activity activity) {
        View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
        if (decor == null) {
            return false;
        }
        int tall = activity.getResources().getDisplayMetrics().heightPixels * 2 / 5;
        return walkOverlay(decor, tall);
    }

    private static boolean walkOverlay(View view, int tall) {
        if (view.getVisibility() != View.VISIBLE) {
            return false;
        }
        String name = view.getClass().getName().toLowerCase(Locale.ROOT);
        boolean menu = name.contains("allapps") || name.contains("appsgrid")
                || name.contains("folder") || name.contains("popupcontainer")
                || name.contains("drawer") || name.contains("applibrary");
        if (menu && view.getHeight() > tall && view.getAlpha() > 0.4f) {
            return true;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (walkOverlay(group.getChildAt(i), tall)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean emptySpot(Activity activity, float x, float y) {
        View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
        View hit = decor == null ? null : deepest(decor, x, y);
        if (hit == null) {
            return true;
        }
        String name = hit.getClass().getName().toLowerCase(Locale.ROOT);
        if (name.contains("bubble") || name.contains("folder") || name.contains("widget")
                || name.contains("hotseat") || name.contains("allapps") || name.contains("search")
                || name.contains("qsb") || name.contains("smartspace") || name.contains("icon")
                || name.contains("taskbar") || name.contains("preview")) {
            return false;
        }
        return !(hit.isClickable() && !(hit instanceof ViewGroup));
    }

    private static View deepest(View view, float x, float y) {
        if (view.getVisibility() != View.VISIBLE || view.getAlpha() < 0.05f) {
            return null;
        }
        int[] loc = new int[2];
        view.getLocationOnScreen(loc);
        if (x < loc[0] || y < loc[1] || x >= loc[0] + view.getWidth() || y >= loc[1] + view.getHeight()) {
            return null;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View child = deepest(group.getChildAt(i), x, y);
                if (child != null) {
                    return child;
                }
            }
        }
        return view;
    }

    private static String readPref(Context context, String key) {
        String live = PrefsBus.peek(key);
        if (live != null && live.length() > 0) {
            return live;
        }
        try {
            Bundle bundle = context.getContentResolver().call(
                    Uri.parse("content://ru.nickstokes215.settings1plus.prefs"),
                    "get", key, null);
            if (bundle != null) {
                String value = bundle.getString(key);
                if (value != null && value.length() > 0) {
                    return value;
                }
            }
        } catch (Throwable ignored) {
        }
        return flag(key, "0");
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
                        Context host = contextOf(param.thisObject);
                        if (!"1".equals(host == null ? flag("desk_recents", "0") : readPref(host, "desk_recents"))) {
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

    private static void fire(Context context) {
        if (context == null) {
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastFire < 700L) {
            return;
        }
        lastFire = now;
        if (open(context)) {
            return;
        }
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
                if (!open(ctx)) {
                    keyevent();
                }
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

    /** true, если недавние реально открылись из этого процесса. */
    private static boolean open(Context ctx) {
        if (ctx == null) {
            return false;
        }
        if (toggleBar(ctx)) {
            return true;
        }
        return toggleQueue();
    }

    private static boolean toggleBar(Context ctx) {
        try {
            Object bar = ctx.getSystemService("statusbar");
            if (bar == null) {
                return false;
            }
            Method method;
            try {
                method = bar.getClass().getMethod("toggleRecentApps");
            } catch (Throwable missing) {
                method = bar.getClass().getDeclaredMethod("toggleRecentApps");
                method.setAccessible(true);
            }
            method.invoke(bar);
            XposedBridge.log("SettingsPlus: недавние через панель");
            return true;
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: toggleRecentApps " + t);
            return false;
        }
    }

    private static boolean toggleQueue() {
        try {
            Class<?> dep = Class.forName("com.android.systemui.Dependency");
            Class<?> queueClass = Class.forName("com.android.systemui.statusbar.CommandQueue");
            Object queue = dep.getMethod("get", Class.class).invoke(null, queueClass);
            if (queue == null) {
                return false;
            }
            Method method;
            try {
                method = queue.getClass().getMethod("toggleRecentApps");
            } catch (Throwable missing) {
                method = queue.getClass().getDeclaredMethod("toggleRecentApps");
                method.setAccessible(true);
            }
            method.invoke(queue);
            XposedBridge.log("SettingsPlus: недавние через очередь команд");
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void keyevent() {
        try {
            Process process = new ProcessBuilder("sh", "-c",
                    "input keyevent 187 || su -c 'input keyevent 187'")
                    .redirectErrorStream(true)
                    .start();
            process.waitFor();
            XposedBridge.log("SettingsPlus: недавние клавишей 187");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: клавиша 187 " + t);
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
