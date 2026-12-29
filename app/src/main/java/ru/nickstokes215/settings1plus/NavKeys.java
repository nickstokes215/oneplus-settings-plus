package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Долгое удержание «Недавние» и двойное нажатие «Домой».
 * Кнопки этой прошивки не зовут обычный клик: они впрыскивают клавишу.
 * Дом — код 3, недавние — 187. Пока действие не выбрано, клавиша проходит как есть.
 */
public final class NavKeys {

    private static final int HOME = 3;
    private static final int RECENTS = 187;
    private static final int LONG_PRESS = KeyEvent.FLAG_LONG_PRESS;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean hooked;
    private static int homeTaps;
    private static int homeToken;
    private static long homeLast;
    private static String homeVia = "";
    private static View homeView;
    private static Method homeMethod;
    private static Object homeReceiver;
    private static Method injectMethod;
    private static Object injectHost;
    private static int injectMode;
    private static int injectExtra = -1;
    private static View recentView;
    private static int recentToken;
    private static boolean recentAte;
    private static long recentLast;
    private static boolean replaying;

    private static final java.util.HashSet<Class<?>> HOOKED = new java.util.HashSet<Class<?>>();

    private NavKeys() {
    }

    public static void install(ClassLoader loader) {
        if (hooked) {
            return;
        }
        hooked = true;
        String[] names = {
                "com.android.systemui.navigationbar.views.buttons.KeyButtonView",
                "com.android.systemui.navigationbar.buttons.KeyButtonView",
                "com.android.systemui.statusbar.policy.KeyButtonView",
                "com.oplus.systemui.navigationbar.buttons.KeyButtonView",
                "com.oplus.systemui.navigationbar.views.buttons.KeyButtonView",
                "com.oplus.systemui.navigationbar.views.buttons.OplusKeyButtonView",
                "com.oplusos.systemui.navigationbar.buttons.KeyButtonView"
        };
        for (int i = 0; i < names.length; i++) {
            try {
                hookButtons(Class.forName(names[i], false, loader));
            } catch (Throwable ignored) {
            }
        }
        try {
            XposedBridge.hookAllMethods(ClassLoader.class, "loadClass", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object result = param.getResult();
                    if (result instanceof Class && ((Class<?>) result).getName().endsWith("KeyButtonView")) {
                        hookButtons((Class<?>) result);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        hookPress(View.class, "performClick", false);
        hookPress(View.class, "performLongClick", true);
        try {
            XposedBridge.hookAllMethods(View.class, "onTouchEvent", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    onTouch(param);
                }
            });
        } catch (Throwable ignored) {
        }
        hookInject("android.hardware.input.InputManager");
        hookInject("android.hardware.input.InputManagerGlobal");
        XposedBridge.log("SettingsPlus: кнопки навигации слушаются");
    }

    private static void hookButtons(Class<?> clazz) {
        if (clazz == null || !View.class.isAssignableFrom(clazz)) {
            return;
        }
        synchronized (HOOKED) {
            if (!HOOKED.add(clazz)) {
                return;
            }
        }
        hookPress(clazz, "performClick", false);
        hookPress(clazz, "performLongClick", true);
    }

    private static void hookPress(Class<?> clazz, String name, boolean longPress) {
        try {
            XposedBridge.hookAllMethods(clazz, name, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (longPress) {
                        onLong(param);
                    } else {
                        onClick(param);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void hookInject(String className) {
        try {
            Class<?> clazz = Class.forName(className);
            XposedBridge.hookAllMethods(clazz, "injectInputEvent", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    onInject(param);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void onClick(XC_MethodHook.MethodHookParam param) {
        if (!(param.thisObject instanceof View) || !navView((View) param.thisObject)) {
            return;
        }
        int code = codeOf(param.thisObject);
        if (code != HOME) {
            return;
        }
        String act = flag("nav_home2", "none");
        if ("none".equals(act)) {
            return;
        }
        param.setResult(Boolean.TRUE);
        homeMethod = (Method) param.method;
        homeReceiver = param.thisObject;
        homeView = (View) param.thisObject;
        countHome("click");
    }

    private static void onLong(XC_MethodHook.MethodHookParam param) {
        if (!(param.thisObject instanceof View) || !navView((View) param.thisObject)) {
            return;
        }
        int code = codeOf(param.thisObject);
        if (code != RECENTS) {
            return;
        }
        String act = flag("nav_recent", "none");
        if ("none".equals(act)) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - recentLast < 400L) {
            param.setResult(Boolean.TRUE);
            return;
        }
        recentLast = now;
        recentAte = true;
        recentView = (View) param.thisObject;
        param.setResult(Boolean.TRUE);
        run(act, recentView);
    }

    private static void onTouch(XC_MethodHook.MethodHookParam param) {
        if (!(param.thisObject instanceof View) || param.args == null || param.args.length == 0) {
            return;
        }
        View view = (View) param.thisObject;
        String name = view.getClass().getName();
        if (name.indexOf("KeyButton") < 0 && name.indexOf("Navbar") < 0 && name.indexOf("NavigationBar") < 0) {
            return;
        }
        if (!(param.args[0] instanceof MotionEvent)) {
            return;
        }
        int code = codeOf(view);
        if (code != RECENTS) {
            if (code == HOME) {
                homeView = view;
            }
            return;
        }
        recentView = view;
        String act = flag("nav_recent", "none");
        if ("none".equals(act)) {
            return;
        }
        int action = ((MotionEvent) param.args[0]).getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            final int token = ++recentToken;
            final String chosen = act;
            MAIN.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (token != recentToken || recentAte) {
                        return;
                    }
                    if (!view.isPressed()) {
                        return;
                    }
                    recentAte = true;
                    recentLast = SystemClock.uptimeMillis();
                    NavKeys.run(chosen, view);
                }
            }, 420L);
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (!recentAte) {
                recentToken++;
            }
        }
    }

    private static void onInject(XC_MethodHook.MethodHookParam param) {
        if (replaying || param.args == null || param.args.length == 0 || !(param.args[0] instanceof KeyEvent)) {
            return;
        }
        KeyEvent event = (KeyEvent) param.args[0];
        int code = event.getKeyCode();
        if (code != HOME && code != RECENTS) {
            return;
        }
        int action = event.getAction();
        int flags = event.getFlags();
        boolean longPress = (flags & LONG_PRESS) != 0;
        if (code == RECENTS) {
            String act = flag("nav_recent", "none");
            if ("none".equals(act)) {
                return;
            }
            if (longPress || recentAte) {
                block(param);
                if (longPress && action == KeyEvent.ACTION_DOWN && !recentAte) {
                    recentAte = true;
                    recentLast = SystemClock.uptimeMillis();
                    run(act, recentView);
                }
                if (action == KeyEvent.ACTION_UP) {
                    recentAte = false;
                }
            }
            return;
        }
        String act = flag("nav_home2", "none");
        if ("none".equals(act) || longPress) {
            return;
        }
        rememberInject(param);
        block(param);
        if (action == KeyEvent.ACTION_UP) {
            countHome("key");
        }
    }

    private static void countHome(String via) {
        long now = SystemClock.uptimeMillis();
        if (now - homeLast < 80L) {
            return;
        }
        homeLast = now;
        homeVia = via;
        homeTaps++;
        buzzHome();
        final int token = ++homeToken;
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (token != homeToken) {
                    return;
                }
                int taps = homeTaps;
                homeTaps = 0;
                if (taps >= 2) {
                    NavKeys.run(flag("nav_home2", "none"), homeView);
                    return;
                }
                replayHome();
            }
        }, 320L);
    }

    /** Обычное нажатие «Домой», пока для двойного тапа выбрано своё действие. Системный щелчок мы в этот момент съедаем. */
    private static void buzzHome() {
        Context ctx = homeView != null ? homeView.getContext() : null;
        if (ctx == null) {
            try {
                ctx = (Context) Class.forName("android.app.ActivityThread")
                        .getMethod("currentApplication").invoke(null);
            } catch (Throwable ignored) {
            }
        }
        if (ctx != null) {
            buzz(ctx, false);
        }
    }

    private static void replayHome() {
        replaying = true;
        try {
            long now = SystemClock.uptimeMillis();
            KeyEvent down = new KeyEvent(now, now, KeyEvent.ACTION_DOWN, HOME, 0, 0, -1, 0, 0, 0x101);
            KeyEvent up = new KeyEvent(now, now + 30L, KeyEvent.ACTION_UP, HOME, 0, 0, -1, 0, 0, 0x101);
            if (injectMethod != null && injectHost != null) {
                if (injectExtra >= 0) {
                    XposedBridge.invokeOriginalMethod(injectMethod, injectHost, new Object[]{down, injectMode, injectExtra});
                    XposedBridge.invokeOriginalMethod(injectMethod, injectHost, new Object[]{up, injectMode, injectExtra});
                } else {
                    XposedBridge.invokeOriginalMethod(injectMethod, injectHost, new Object[]{down, injectMode});
                    XposedBridge.invokeOriginalMethod(injectMethod, injectHost, new Object[]{up, injectMode});
                }
                return;
            }
            Class<?> manager = Class.forName("android.hardware.input.InputManager");
            Object host = manager.getMethod("getInstance").invoke(null);
            Method found = null;
            Method[] methods = manager.getMethods();
            for (int i = 0; i < methods.length; i++) {
                if ("injectInputEvent".equals(methods[i].getName()) && methods[i].getParameterTypes().length >= 2) {
                    found = methods[i];
                    break;
                }
            }
            if (found == null || host == null) {
                return;
            }
            if (found.getParameterTypes().length >= 3) {
                found.invoke(host, down, Integer.valueOf(0), Integer.valueOf(0));
                found.invoke(host, up, Integer.valueOf(0), Integer.valueOf(0));
            } else {
                found.invoke(host, down, Integer.valueOf(0));
                found.invoke(host, up, Integer.valueOf(0));
            }
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: дом " + t.getClass().getSimpleName());
        } finally {
            replaying = false;
        }
    }

    private static void rememberInject(XC_MethodHook.MethodHookParam param) {
        if (!(param.method instanceof Method)) {
            return;
        }
        injectMethod = (Method) param.method;
        injectHost = param.thisObject;
        injectMode = 0;
        injectExtra = -1;
        if (param.args.length > 1 && param.args[1] instanceof Integer) {
            injectMode = (Integer) param.args[1];
        }
        if (param.args.length > 2 && param.args[2] instanceof Integer) {
            injectExtra = (Integer) param.args[2];
        }
    }

    private static void block(XC_MethodHook.MethodHookParam param) {
        if (!(param.method instanceof Method)) {
            param.setResult(null);
            return;
        }
        Class<?> ret = ((Method) param.method).getReturnType();
        if (ret == boolean.class) {
            param.setResult(Boolean.FALSE);
        } else if (ret == int.class) {
            param.setResult(Integer.valueOf(0));
        } else {
            param.setResult(null);
        }
    }

    private static boolean navView(View view) {
        View cur = view;
        for (int i = 0; i < 4 && cur != null; i++) {
            String name = cur.getClass().getName();
            if (name.contains("KeyButton") || name.contains("NavigationBar") || name.contains("Navbar")) {
                return true;
            }
            Object parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
        return false;
    }

    private static int codeOf(Object view) {
        if (view == null) {
            return 0;
        }
        Class<?> type = view.getClass();
        while (type != null && type != Object.class) {
            try {
                Method method = type.getDeclaredMethod("getCode");
                method.setAccessible(true);
                Object code = method.invoke(view);
                if (code instanceof Integer) {
                    int value = (Integer) code;
                    if (value == HOME || value == RECENTS) {
                        return value;
                    }
                }
            } catch (Throwable ignored) {
            }
            Field[] fields = type.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                Field field = fields[i];
                if (field.getType() != int.class) {
                    continue;
                }
                String name = field.getName().toLowerCase(java.util.Locale.ROOT);
                if (!name.contains("code")) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    int value = field.getInt(view);
                    if (value == HOME || value == RECENTS) {
                        return value;
                    }
                } catch (Throwable ignored) {
                }
            }
            type = type.getSuperclass();
        }
        if (view instanceof View) {
            View button = (View) view;
            CharSequence desc = button.getContentDescription();
            String text = desc == null ? "" : desc.toString().toLowerCase(java.util.Locale.ROOT);
            if (text.contains("home") || text.contains("домой") || text.contains("главн")) {
                return HOME;
            }
            if (text.contains("recent") || text.contains("недавн") || text.contains("обзор") || text.contains("последн")) {
                return RECENTS;
            }
            try {
                int id = button.getId();
                if (id != View.NO_ID) {
                    String entry = button.getResources().getResourceEntryName(id).toLowerCase(java.util.Locale.ROOT);
                    if (entry.contains("home")) {
                        return HOME;
                    }
                    if (entry.contains("recent") || entry.contains("overview")) {
                        return RECENTS;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return 0;
    }

    private static void recents(Context ctx) {
        try {
            Object bar = ctx.getSystemService("statusbar");
            if (bar != null) {
                try {
                    bar.getClass().getMethod("toggleRecentApps").invoke(bar);
                    return;
                } catch (Throwable ignored) {
                }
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
        Context ctx = view != null ? view.getContext() : null;
        if (ctx == null) {
            try {
                ctx = (Context) Class.forName("android.app.ActivityThread")
                        .getMethod("currentApplication").invoke(null);
            } catch (Throwable ignored) {
            }
        }
        if (ctx == null || act == null || "none".equals(act)) {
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
            } else {
                return;
            }
            buzz(ctx, true);
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: кнопка навигации " + t.getClass().getSimpleName());
        }
    }

    /** Обычное нажатие слабее кастомного, но оба читают свою шкалу 0–100. */
    private static void buzz(Context ctx, boolean custom) {
        try {
            android.os.Vibrator vibrator = (android.os.Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator == null) {
                return;
            }
            int level = 0;
            try {
                level = Integer.parseInt(flag(custom ? "nav_buzz_act" : "nav_buzz_home", custom ? "80" : "60"));
            } catch (Throwable ignored) {
            }
            if (level < 0) {
                level = 0;
            }
            if (level > 100) {
                level = 100;
            }
            if (level == 0) {
                return;
            }
            int amp = Math.min(255, custom ? 160 + level : 100 + level * 3 / 2);
            int ms = custom ? 30 + level * 2 : 20 + level;
            if (android.os.Build.VERSION.SDK_INT < 26) {
                vibrator.vibrate(ms);
                return;
            }
            if (!custom) {
                vibrator.vibrate(android.os.VibrationEffect.createOneShot(ms, amp));
                return;
            }
            long[] times = new long[] {0L, ms, 35L, ms, 35L, ms};
            int[] amps = new int[] {0, amp, 0, amp, 0, Math.min(255, amp)};
            vibrator.vibrate(android.os.VibrationEffect.createWaveform(times, amps, -1));
        } catch (Throwable ignored) {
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
