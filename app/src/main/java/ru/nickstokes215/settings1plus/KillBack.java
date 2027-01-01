/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Основано на KillAppNow, автор samahmed.
 * https://github.com/samahmed/KillAppNow
 * Лицензия оригинала: Mozilla Public License 2.0
 * (third_party/KillAppNow/MPL-2.0.txt).
 *
 * Порт в «Настройки 1+». Оригинал вешает один хук на
 * PhoneWindowManager.interceptKeyBeforeQueueing в процессе android
 * и закрывает первый процесс с IMPORTANCE_FOREGROUND, если клавиша
 * «Назад» удерживается дольше 300 мс.
 * Здесь то же удержание, но контроллер не кэшируется: клавиша системного
 * сервера, кнопка панели задач лаунчера и жест края живут отдельно
 * и читают displayId того экрана, где палец нажат сейчас.
 */
package ru.nickstokes215.settings1plus;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Display;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Toast;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Удержание «Назад» закрывает приложение на сфокусированном экране. */
public final class KillBack {

    static final String KEY_ON = "kill_back";
    static final String KEY_MS = "kill_back_ms";
    public static final String TOAST = "ru.nickstokes215.settings1plus.KILL_TOAST";
    static final String KEY_PKGS = "kill_back_pkgs";
    private static final String ACTION = "ru.nickstokes215.settings1plus.action.KILL_BACK";
    private static final String TAG = "SettingsPlus: назад";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static boolean systemHooked;
    private static boolean barsHooked;
    private static boolean receiverOn;
    private static Context systemContext;
    private static int token;
    private static int pendingDisplay = Display.INVALID_DISPLAY;
    private static String pendingHook = "";
    private static boolean keyHolding;
    private static long lastKill;
    private static final WeakHashMap<Object, float[]> finger = new WeakHashMap<Object, float[]>();

    private KillBack() {
    }

    /** Процесс android: клавиша «Назад» и приём запроса с большого экрана. */
    public static void installSystem(ClassLoader loader) {
        if (systemHooked) {
            return;
        }
        systemHooked = true;
        systemContext = systemContext();
        hookPolicy(loader, "com.android.server.policy.PhoneWindowManager");
        hookPolicy(loader, "com.oplus.server.policy.OplusPhoneWindowManager");
        hookPolicy(loader, "com.android.server.policy.OemPhoneWindowManager");
        try {
            XposedBridge.hookAllMethods(ClassLoader.class, "loadClass", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object result = param.getResult();
                    if (result instanceof Class && policyName(((Class<?>) result).getName())) {
                        hookPolicyClass((Class<?>) result);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + " loadClass " + t.getClass().getSimpleName());
        }
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                listen(systemContext);
                hear(systemContext);
                RecentsClear.install(systemContext);
            }
        });
        XposedBridge.log(TAG + " системный сервер слушает клавишу, контекст="
                + (systemContext == null ? Tr.t("нет") : Tr.t("есть")));
    }

    /** Интерфейс и лаунчер: панель задач, кнопки навигации, жест края. */
    public static void installBars(ClassLoader loader) {
        android.os.Handler handler = MAIN;
        handler.post(new Runnable() {
            @Override
            public void run() {
                Context app = uiContext();
                if (app == null) {
                    return;
                }
                try {
                    String pkg = app.getPackageName();
                    if (pkg != null && pkg.contains("launcher")) {
                        RecentsClear.watchLauncher(app);
                    }
                } catch (Throwable ignored) {
                }
            }
        });
        if (barsHooked) {
            return;
        }
        barsHooked = true;
        String[] names = {
                "com.android.systemui.navigationbar.views.buttons.KeyButtonView",
                "com.android.systemui.navigationbar.buttons.KeyButtonView",
                "com.android.systemui.statusbar.policy.KeyButtonView",
                "com.oplus.systemui.navigationbar.buttons.KeyButtonView",
                "com.oplus.systemui.navigationbar.views.buttons.KeyButtonView",
                "com.oplus.systemui.navigationbar.views.buttons.OplusKeyButtonView",
                "com.android.systemui.navigationbar.gestural.EdgeBackGestureHandler",
                "com.android.systemui.navigationbar.gestural.BackGestureHandler",
                "com.oplus.systemui.navigationbar.gesture.OplusEdgeBackGestureHandler",
                "com.oplus.systemui.navigationbar.gesture.sidegesture.OplusSideGestureDetector",
                "com.android.launcher3.taskbar.TaskbarNavButtonController",
                "com.android.launcher3.taskbar.NavbarButtonsViewController",
                "com.android.launcher3.taskbar.TaskbarActivityContext",
                "com.oplus.launcher.taskbar.OplusTaskbarNavButtonController",
                "com.oplus.launcher3.taskbar.OplusTaskbarNavButtonController"
        };
        for (int i = 0; i < names.length; i++) {
            try {
                armClass(Class.forName(names[i], false, loader));
            } catch (Throwable ignored) {
            }
        }
        try {
            XposedBridge.hookAllMethods(View.class, "dispatchTouchEvent", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    onViewTouch(param);
                }
            });
            XposedBridge.hookAllMethods(View.class, "onTouchEvent", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    onViewTouch(param);
                }
            });
            XposedBridge.hookAllMethods(View.class, "performLongClick", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    onViewLong(param);
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + " кнопки " + t.getClass().getSimpleName());
        }
        try {
            XposedBridge.hookAllMethods(ClassLoader.class, "loadClass", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object result = param.getResult();
                    if (result instanceof Class && barName(((Class<?>) result).getName())) {
                        armClass((Class<?>) result);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + " поздний класс " + t.getClass().getSimpleName());
        }
        XposedBridge.log(TAG + " панели слушают удержание");
        try {
            Object app = Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
            if (app instanceof Context) {
                Context ctx = (Context) app;
                String pkg = ctx.getPackageName();
                if (pkg != null && pkg.contains("systemui")) {
                    registerPlate(ctx);
                }
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " надпись " + t.getClass().getSimpleName());
        }
    }

    private static boolean policyName(String name) {
        return name != null && (name.endsWith("PhoneWindowManager") || name.contains("OplusPhoneWindow"));
    }

    private static boolean barName(String name) {
        if (name == null) {
            return false;
        }
        return name.contains("KeyButtonView")
                || name.contains("EdgeBackGesture")
                || name.contains("BackGesture")
                || name.contains("OplusBack")
                || name.contains("SideGesture")
                || name.contains("TaskbarNav")
                || name.contains("NavbarButtons")
                || name.contains("NavButtonController")
                || name.contains("Taskbar");
    }

    private static void hookPolicy(ClassLoader loader, String name) {
        try {
            hookPolicyClass(Class.forName(name, false, loader));
        } catch (Throwable ignored) {
        }
    }

    private static void hookPolicyClass(Class<?> clazz) {
        if (clazz == null) {
            return;
        }
        hookNamed(clazz, "interceptKeyBeforeQueueing");
        hookNamed(clazz, "interceptKeyBeforeDispatching");
    }

    private static final java.util.HashSet<String> ARMED = new java.util.HashSet<String>();

    private static void armClass(Class<?> clazz) {
        if (clazz == null) {
            return;
        }
        String name = clazz.getName();
        synchronized (ARMED) {
            if (!ARMED.add(name)) {
                return;
            }
        }
        XposedBridge.log(TAG + " класс " + name);
        Method[] methods;
        try {
            methods = clazz.getDeclaredMethods();
        } catch (Throwable t) {
            return;
        }
        for (int i = 0; i < methods.length; i++) {
            String method = methods[i].getName().toLowerCase(Locale.ROOT);
            boolean press = method.contains("longclick") || method.contains("longpress") || method.contains("onlong");
            boolean motion = "onmotionevent".equals(method) || "ontouchevent".equals(method);
            if (press) {
                hookNamed(clazz, methods[i].getName());
            } else if (motion && (name.contains("EdgeBack") || name.contains("BackGesture") || name.contains("SideGesture"))) {
                hookNamed(clazz, methods[i].getName());
            }
        }
    }

    private static void hookNamed(final Class<?> clazz, final String method) {
        try {
            XposedBridge.hookAllMethods(clazz, method, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    dispatch(param, clazz.getName(), method);
                }
            });
            XposedBridge.log(TAG + " хук " + clazz.getSimpleName() + "." + method);
        } catch (Throwable t) {
            XposedBridge.log(TAG + " хук не встал " + clazz.getSimpleName() + "." + method
                    + " " + t.getClass().getSimpleName());
        }
    }

    private static void dispatch(XC_MethodHook.MethodHookParam param, String className, String method) {
        try {
            String low = method.toLowerCase(Locale.ROOT);
            if ("interceptkeybeforequeueing".equals(low) || "interceptkeybeforedispatching".equals(low)) {
                onKey(param, className + "." + method);
                return;
            }
            if ("onmotionevent".equals(low) || ("ontouchevent".equals(low) && className.contains("Gesture"))) {
                onGesture(param, className + "." + method);
                return;
            }
            if (backSignal(param, className, method)) {
                int display = displayOf(param);
                XposedBridge.log(TAG + " displayId=" + display + " хук=" + className + "." + method + " пакет=ещё не выбран");
                noteLong(contextOf(param), display, className + "." + method);
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " сбой " + className + "." + method + " " + t.getClass().getSimpleName());
        }
    }

    private static void onKey(XC_MethodHook.MethodHookParam param, String hook) {
        KeyEvent event = null;
        if (param.args != null) {
            for (int i = 0; i < param.args.length; i++) {
                if (param.args[i] instanceof KeyEvent) {
                    event = (KeyEvent) param.args[i];
                    break;
                }
            }
        }
        if (event == null || event.getKeyCode() != KeyEvent.KEYCODE_BACK) {
            return;
        }
        int action = event.getAction();
        int display = eventDisplay(event);
        if (action == KeyEvent.ACTION_DOWN) {
            if (keyHolding) {
                return;
            }
            keyHolding = true;
            XposedBridge.log(TAG + " displayId=" + display + " хук=" + hook + " вниз");
            arm(display, hook);
            return;
        }
        if (action == KeyEvent.ACTION_UP || (event.getFlags() & KeyEvent.FLAG_CANCELED) != 0) {
            keyHolding = false;
            disarm();
        }
    }

    private static void onViewTouch(XC_MethodHook.MethodHookParam param) {
        try {
            if (!(param.thisObject instanceof View) || param.args == null || param.args.length == 0) {
                return;
            }
            View view = (View) param.thisObject;
            View hit = null;
            View cur = view;
            for (int i = 0; i < 12 && cur != null; i++) {
                if (backView(cur)) {
                    hit = cur;
                    break;
                }
                Object parent = cur.getParent();
                cur = parent instanceof View ? (View) parent : null;
            }
            if (hit == null) {
                return;
            }
            view = hit;
            if (!(param.args[0] instanceof MotionEvent)) {
                return;
            }
            MotionEvent event = (MotionEvent) param.args[0];
            int action = event.getActionMasked();
            int display = eventDisplay(event);
            if (display == Display.INVALID_DISPLAY) {
                display = displayOfView(view);
            }
            if (action == MotionEvent.ACTION_DOWN) {
                XposedBridge.log(TAG + " displayId=" + display + " хук=" + view.getClass().getName() + ".onTouchEvent вниз");
                arm(display, view.getClass().getName() + ".onTouchEvent");
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                disarm();
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " касание " + t.getClass().getSimpleName());
        }
    }

    private static void onViewLong(XC_MethodHook.MethodHookParam param) {
        try {
            if (!(param.thisObject instanceof View)) {
                return;
            }
            View view = (View) param.thisObject;
            if (!backView(view)) {
                return;
            }
            int display = displayOfView(view);
            XposedBridge.log(TAG + " displayId=" + display + " хук=" + view.getClass().getName() + ".performLongClick пакет=ещё не выбран");
            noteLong(view.getContext(), display, view.getClass().getName() + ".performLongClick");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " долгое " + t.getClass().getSimpleName());
        }
    }

    private static void onGesture(XC_MethodHook.MethodHookParam param, String hook) {
        MotionEvent event = null;
        if (param.args != null) {
            for (int i = 0; i < param.args.length; i++) {
                if (param.args[i] instanceof MotionEvent) {
                    event = (MotionEvent) param.args[i];
                    break;
                }
            }
        }
        if (event == null) {
            return;
        }
        int action = event.getActionMasked();
        Object host = param.thisObject;
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            synchronized (finger) {
                finger.put(host, new float[]{event.getX(), event.getY()});
            }
            int display = eventDisplay(event);
            XposedBridge.log(TAG + " displayId=" + display + " хук=" + hook + " край");
            arm(display, hook);
            return;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            float[] start;
            synchronized (finger) {
                start = finger.get(host);
            }
            if (start == null) {
                return;
            }
            float slop = slop(contextOf(param));
            if (Math.abs(event.getX() - start[0]) > slop || Math.abs(event.getY() - start[1]) > slop) {
                disarm();
            }
            return;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            synchronized (finger) {
                finger.remove(host);
            }
            disarm();
        }
    }

    private static boolean navish(String name) {
        if (name == null) {
            return false;
        }
        String low = name.toLowerCase(Locale.ROOT);
        return low.contains("keybutton")
                || low.contains("navbutton")
                || low.contains("navbar")
                || low.contains("navigationbar")
                || low.contains("taskbar")
                || low.contains("back");
    }

    private static boolean backView(View view) {
        if (view == null) {
            return false;
        }
        CharSequence desc = view.getContentDescription();
        if (desc != null) {
            String text = desc.toString().trim().toLowerCase(Locale.ROOT);
            if ((text.contains("назад") || text.contains("back"))
                    && !text.contains("feedback") && !text.contains("callback")) {
                return true;
            }
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                CharSequence tip = view.getTooltipText();
                if (tip != null) {
                    String text = tip.toString().trim().toLowerCase(Locale.ROOT);
                    if (text.contains("назад") || text.contains("back")) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        String id = "";
        try {
            if (view.getId() != View.NO_ID) {
                id = view.getResources().getResourceEntryName(view.getId()).toLowerCase(Locale.ROOT);
            }
        } catch (Throwable ignored) {
        }
        if (id.contains("back") && !id.contains("background") && !id.contains("backdrop")
                && !id.contains("backlight") && !id.contains("feedback")) {
            return true;
        }
        String name = view.getClass().getName().toLowerCase(Locale.ROOT);
        if (!(name.contains("button") || name.contains("key") || name.contains("nav")
                || name.contains("back") || name.contains("taskbar"))) {
            return false;
        }
        int code = keyCode(view);
        if (code == KeyEvent.KEYCODE_BACK) {
            return true;
        }
        String blob = (view.getClass().getName() + " " + id).toLowerCase(Locale.ROOT);
        return blob.contains("back") && (blob.contains("key") || blob.contains("nav") || blob.contains("button") || blob.contains("task"));
    }

    private static int keyCode(Object view) {
        try {
            Method method = view.getClass().getMethod("getCode");
            Object code = method.invoke(view);
            if (code instanceof Integer && ((Integer) code).intValue() > 0) {
                return ((Integer) code).intValue();
            }
        } catch (Throwable ignored) {
        }
        String[] fields = {"mCode", "mKeyCode", "keyCode", "mButtonType"};
        for (int i = 0; i < fields.length; i++) {
            try {
                Object value = XposedHelpers.getObjectField(view, fields[i]);
                if (value instanceof Integer) {
                    return (Integer) value;
                }
            } catch (Throwable ignored) {
            }
            try {
                int value = intField(view, fields[i], -1);
                if (value > 0) {
                    return value;
                }
            } catch (Throwable ignored) {
            }
        }
        return -1;
    }

    private static boolean backSignal(XC_MethodHook.MethodHookParam param, String className, String method) {
        boolean viewBack = param.thisObject instanceof View && backView((View) param.thisObject);
        boolean typeBack = false;
        boolean typeOther = false;
        if (param.args != null) {
            for (int i = 0; i < param.args.length; i++) {
                Object arg = param.args[i];
                if (arg instanceof View && backView((View) arg)) {
                    viewBack = true;
                } else if (arg instanceof KeyEvent && ((KeyEvent) arg).getKeyCode() == KeyEvent.KEYCODE_BACK) {
                    viewBack = true;
                } else if (arg instanceof Integer) {
                    int value = (Integer) arg;
                    if (value == 1) {
                        typeBack = true;
                    } else if (value == 2 || value == 4 || value == 8) {
                        typeOther = true;
                    }
                }
            }
        }
        if (viewBack) {
            return true;
        }
        if (typeOther && !typeBack) {
            return false;
        }
        String blob = (className + " " + method).toLowerCase(Locale.ROOT);
        if (typeBack && (blob.contains("nav") || blob.contains("taskbar") || blob.contains("back") || blob.contains("button"))) {
            return true;
        }
        return blob.contains("back") && (blob.contains("long") || blob.contains("press"));
    }

    private static long downAt;

    private static void arm(int displayId, String hook) {
        if (!on()) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (downAt == 0L) {
            downAt = now;
        }
        final int mine = ++token;
        pendingDisplay = displayId;
        pendingHook = hook;
        final int total = holdMs();
        int wait = total - (int) (now - downAt);
        if (wait < 0) {
            wait = 0;
        }
        XposedBridge.log(TAG + " жду " + wait + " мс, порог " + total);
        final int delay = wait;
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (mine != token) {
                    return;
                }
                downAt = 0L;
                requestKill(anyContext(), pendingDisplay, pendingHook, true);
            }
        }, delay);
    }

    private static void noteLong(Context ctx, int display, String hook) {
        Tr.attach(ctx);
        if (!on() || downAt != 0L) {
            return;
        }
        downAt = SystemClock.uptimeMillis() - 400L;
        arm(display, hook);
    }

    private static void disarm() {
        token++;
        downAt = 0L;
    }

    private static void requestKill(Context ctx, int displayId, String hook, boolean relay) {
        Tr.attach(ctx);
        try {
            if (!on()) {
                XposedBridge.log(TAG + " displayId=" + displayId + " хук=" + hook + " выключено");
                return;
            }
            long now = SystemClock.uptimeMillis();
            if (now - lastKill < 1200L) {
                return;
            }
            if (ctx == null) {
                ctx = anyContext();
            }
            String pkg = ctx == null ? "" : topPackage(ctx, displayId);
            if (pkg.length() > 0 && shielded(ctx, pkg)) {
                XposedBridge.log(TAG + " пакет=" + pkg + " в белом списке, не закрываю");
                if (uiProcess()) {
                    say(uiContext(), "«" + labelOf(ctx, pkg) + Tr.t("» в белом списке, не закрываю."), displayId);
                }
                return;
            }
            XposedBridge.log(TAG + " displayId=" + displayId + " хук=" + hook + " пакет="
                    + (pkg.length() == 0 ? Tr.t("узнает модуль") : pkg));
            lastKill = now;
            if (uiProcess()) {
                String name = pkg.length() == 0 ? "" : labelOf(ctx, pkg);
                String pattern = LiveFlag.get("kill_toast", "").trim();
                if (pattern.length() == 0) {
                    pattern = Tr.t("Приложение {name} закрыто.");
                }
                say(uiContext(), pattern.replace("{name}", name.length() == 0 ? "приложение" : name), displayId);
            }
            stopLater(ctx, displayId, pkg);
            if (pkg.length() > 0) {
                dropCard(ctx, pkg);
                sendForget(ctx, pkg);
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " закрытие " + t.getClass().getSimpleName() + " " + t.getMessage());
        }
    }

    private static void sendForget(Context ctx, String pkg) {
        Tr.attach(ctx);
        if (ctx == null || pkg == null || pkg.length() == 0) {
            return;
        }
        try {
            Intent forget = new Intent(RecentsClear.FORGET);
            forget.setPackage("android");
            forget.putExtra("pkg", pkg);
            forget.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            ctx.sendBroadcast(forget);
        } catch (Throwable ignored) {
        }
        try {
            Intent launcher = new Intent(RecentsClear.FORGET);
            launcher.putExtra("pkg", pkg);
            launcher.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            launcher.setPackage("com.android.launcher");
            ctx.sendBroadcast(launcher);
            Intent oplus = new Intent(RecentsClear.FORGET);
            oplus.putExtra("pkg", pkg);
            oplus.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            oplus.setPackage("com.oplus.launcher");
            ctx.sendBroadcast(oplus);
        } catch (Throwable ignored) {
        }
    }

    private static void relay(Context ctx, int displayId, String hook) {
        Tr.attach(ctx);
        if (ctx == null) {
            XposedBridge.log(TAG + " запрос без контекста хук=" + hook);
            return;
        }
        try {
            Intent intent = new Intent(ACTION);
            intent.setPackage("android");
            intent.putExtra("display", displayId);
            intent.putExtra("hook", hook == null ? "" : hook);
            intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            ctx.sendBroadcast(intent);
            XposedBridge.log(TAG + " запрос в системный сервер displayId=" + displayId + " хук=" + hook);
        } catch (Throwable t) {
            XposedBridge.log(TAG + " запрос " + t.getClass().getSimpleName());
        }
    }

    private static void listen(Context ctx) {
        Tr.attach(ctx);
        if (receiverOn || ctx == null) {
            return;
        }
        receiverOn = true;
        try {
            IntentFilter filter = new IntentFilter(ACTION);
            ctx.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    try {
                        if (intent == null) {
                            return;
                        }
                        int display = intent.getIntExtra("display", Display.INVALID_DISPLAY);
                        String hook = intent.getStringExtra("hook");
                        Context host = systemContext != null ? systemContext : context;
                        requestKill(host, display, hook == null ? Tr.t("приём") : hook, false);
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + " приём " + t.getClass().getSimpleName());
                    }
                }
            }, filter, Context.RECEIVER_EXPORTED);
            XposedBridge.log(TAG + " приём запроса включён");
        } catch (Throwable t) {
            receiverOn = false;
            XposedBridge.log(TAG + " приём не встал " + t.getClass().getSimpleName());
        }
    }

    private static boolean toastHere(Context ctx) {
        Tr.attach(ctx);
        if (ctx == null) {
            return false;
        }
        try {
            return !"android".equals(ctx.getPackageName());
        } catch (Throwable t) {
            return true;
        }
    }

    /** Склеивает тосты, у которых перевод съел пробелы: «Gemini:страна», «попытка1из3», «840мс». */
    private static String tidy(String text) {
        if (text == null) {
            return "";
        }
        String s = text.replace('\u00A0', ' ');
        s = s.replaceAll(":(\\S)", ": $1");
        s = s.replaceAll("(\\S)\\(", "$1 (");
        s = s.replaceAll("→", " → ");
        for (int i = 0; i < 3; i++) {
            String next = s.replaceAll("(\\p{L})(\\d)", "$1 $2").replaceAll("(\\d)(\\p{L})", "$1 $2");
            if (next.equals(s)) {
                break;
            }
            s = next;
        }
        s = s.replaceAll("[ \\t]{2,}", " ");
        return s.trim();
    }

    public static void say(Context ctx, String text) {
        Tr.attach(ctx);
        say(ctx, text, Display.INVALID_DISPLAY);
    }

    /** Свой размер, курсив, цвет текста и вид плашки. Остальные надписи это не трогает. */
    public static void sayOwn(Context ctx, String text, int sizeSp, boolean italic, int color, String look) {
        Tr.attach(ctx);
        if (text == null || text.length() == 0) {
            return;
        }
        final Context host = uiContext() != null ? uiContext() : ctx;
        if (host == null) {
            return;
        }
        final String line = tidy(text);
        final int size = sizeSp;
        final boolean slant = italic;
        final int ink = color;
        final String face = look;
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                ownSize = size;
                ownItalic = slant ? 1 : 0;
                ownColor = ink;
                ownLook = face == null || face.length() == 0 ? null : face;
                try {
                    if (!showWindow(host, line, Display.INVALID_DISPLAY)) {
                        XposedBridge.log(TAG + " надпись не встала");
                    }
                } finally {
                    ownSize = -1;
                    ownItalic = 0;
                    ownColor = 0;
                    ownLook = null;
                }
            }
        });
    }

    private static int ownSize = -1;
    private static int ownItalic;
    private static int ownColor;
    private static String ownLook;

    public static void say(Context ctx, String text, int displayId) {
        Tr.attach(ctx);
        if (text == null || text.length() == 0) {
            return;
        }
        final Context host = uiContext() != null ? uiContext() : ctx;
        if (host == null) {
            return;
        }
        final String line = tidy(text);
        final int screen = displayId;
        XposedBridge.log(TAG + " надпись: " + line + " экран=" + screen);
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (!showWindow(host, line, screen)) {
                    XposedBridge.log(TAG + " надпись не встала");
                }
            }
        });
    }

    private static boolean uiProcess() {
        Context ctx = uiContext();
        if (ctx == null) {
            return false;
        }
        try {
            String pkg = ctx.getPackageName();
            return pkg != null && pkg.contains("systemui");
        } catch (Throwable t) {
            return false;
        }
    }

    private static Context uiContext() {
        try {
            Object app = Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
            if (app instanceof Context) {
                return (Context) app;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static int plateMs() {
        try {
            int sec = Integer.parseInt(LiveFlag.get("plate_sec", "4"));
            if (sec < 2) {
                sec = 2;
            }
            if (sec > 10) {
                sec = 10;
            }
            return sec * 1000;
        } catch (Throwable t) {
            return 4000;
        }
    }

    private static int plateGravity() {
        String at = LiveFlag.get("plate_at", "bottom");
        if ("top".equals(at)) {
            return android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL;
        }
        if ("mid".equals(at)) {
            return android.view.Gravity.CENTER;
        }
        return android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL;
    }

    private static int plateOffset(float density) {
        String at = LiveFlag.get("plate_at", "bottom");
        if ("mid".equals(at)) {
            return 0;
        }
        if ("top".equals(at)) {
            return Math.round(72f * density);
        }
        return Math.round(88f * density);
    }

    private static boolean plateOn;
    private static View plate;
    private static android.view.WindowManager plateWm;
    private static final java.util.ArrayList<View> stuck = new java.util.ArrayList<View>();
    private static final java.util.ArrayList<View> choiceViews = new java.util.ArrayList<View>();
    private static final Object CHOICE_LOCK = new Object();
    private static volatile String choicePick = "";

    private static void registerPlate(Context ctx) {
        Tr.attach(ctx);
        if (plateOn || ctx == null) {
            return;
        }
        plateOn = true;
        try {
            IntentFilter filter = new IntentFilter(TOAST);
            ctx.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) {
                        return;
                    }
                    String text = intent.getStringExtra("text");
                    if (text == null || text.length() == 0) {
                        return;
                    }
                    if (!showWindow(context, text, intent.getIntExtra("display", Display.INVALID_DISPLAY))) {
                        XposedBridge.log(TAG + " надпись в Интерфейсе не встала");
                    }
                }
            }, filter, Context.RECEIVER_EXPORTED);
            XposedBridge.log(TAG + " надпись слушает Интерфейс");
        } catch (Throwable t) {
            plateOn = false;
            XposedBridge.log(TAG + " надпись не встала " + t.getClass().getSimpleName());
        }
    }

    private static void hidePlate() {
        View view = plate;
        android.view.WindowManager wm = plateWm;
        plate = null;
        plateWm = null;
        if (view != null && wm != null) {
            try {
                wm.removeView(view);
            } catch (Throwable ignored) {
            }
        }
        for (int i = stuck.size() - 1; i >= 0; i--) {
            View extra = stuck.get(i);
            try {
                if (extra.getParent() instanceof android.view.ViewGroup) {
                    ((android.view.ViewGroup) extra.getParent()).removeView(extra);
                }
            } catch (Throwable ignored) {
            }
        }
        stuck.clear();
    }

    /** Надпись на каждом включённом экране: и на крышке, и на внутреннем. */
    private static boolean showWindow(Context ctx, String text, int displayId) {
        Tr.attach(ctx);
        if (ctx == null || text == null || text.length() == 0) {
            return false;
        }
        hidePlate();
        java.util.HashSet<Integer> painted = paintDisplays(ctx, text);
        boolean wm = addWindows(ctx, text, painted);
        if (!painted.isEmpty() || wm) {
            return true;
        }
        return false;
    }

    private static java.util.HashSet<Integer> paintDisplays(Context ctx, String text) {
        Tr.attach(ctx);
        java.util.HashSet<Integer> ids = new java.util.HashSet<Integer>();
        try {
            Class<?> global = Class.forName("android.view.WindowManagerGlobal");
            Object inst = global.getMethod("getInstance").invoke(null);
            java.lang.reflect.Field field = global.getDeclaredField("mViews");
            field.setAccessible(true);
            Object raw = field.get(inst);
            if (!(raw instanceof List)) {
                return ids;
            }
            java.util.HashMap<Integer, android.view.ViewGroup> best =
                    new java.util.HashMap<Integer, android.view.ViewGroup>();
            java.util.HashMap<Integer, Integer> area = new java.util.HashMap<Integer, Integer>();
            List<?> views = (List<?>) raw;
            for (int i = 0; i < views.size(); i++) {
                Object item = views.get(i);
                if (!(item instanceof android.view.ViewGroup)) {
                    continue;
                }
                android.view.ViewGroup group = (android.view.ViewGroup) item;
                if (!group.isShown() || group.getWindowToken() == null) {
                    continue;
                }
                int w = group.getWidth();
                int h = group.getHeight();
                if (w < 200 || h < 200) {
                    continue;
                }
                int id = 0;
                try {
                    if (group.getDisplay() != null) {
                        id = group.getDisplay().getDisplayId();
                    }
                } catch (Throwable ignored) {
                }
                int space = w * h;
                Integer prev = area.get(Integer.valueOf(id));
                if (prev == null || space > prev.intValue()) {
                    area.put(Integer.valueOf(id), Integer.valueOf(space));
                    best.put(Integer.valueOf(id), group);
                }
            }
            java.util.Iterator<Integer> it = best.keySet().iterator();
            while (it.hasNext()) {
                Integer id = it.next();
                if (stickOn(best.get(id), text, id.intValue())) {
                    ids.add(id);
                }
            }
            if (!ids.isEmpty()) {
                XposedBridge.log(TAG + " надпись экранов " + ids.size() + " id=" + ids);
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " надпись экраны " + t.getClass().getSimpleName());
        }
        return ids;
    }

    private static boolean stickOn(final android.view.ViewGroup parent, String text, int displayId) {
        if (parent == null) {
            return false;
        }
        try {
            parent.setClipChildren(false);
            parent.setClipToPadding(false);
            final android.widget.TextView view = bubble(parent.getContext(), text);
            parent.addView(view, new android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
            stuck.add(view);
            view.bringToFront();
            view.post(new Runnable() {
                @Override
                public void run() {
                    float density = parent.getResources().getDisplayMetrics().density;
                    int width = Math.max(parent.getWidth(), 1);
                    int height = Math.max(parent.getHeight(), 1);
                    float y = height - view.getHeight() - plateOffset(density);
                    if ("top".equals(LiveFlag.get("plate_at", "bottom"))) {
                        y = plateOffset(density);
                    } else if ("mid".equals(LiveFlag.get("plate_at", "bottom"))) {
                        y = (height - view.getHeight()) / 2f;
                    }
                    if (y < 0f) {
                        y = 0f;
                    }
                    view.setTranslationX((width - view.getWidth()) / 2f);
                    view.setTranslationY(y);
                }
            });
            final int hold = plateMs();
            view.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!stuck.contains(view)) {
                        return;
                    }
                    stuck.remove(view);
                    try {
                        parent.removeView(view);
                    } catch (Throwable ignored) {
                    }
                }
            }, hold);
            XposedBridge.log(TAG + " надпись вклеена экран=" + displayId);
            return true;
        } catch (Throwable t) {
            XposedBridge.log(TAG + " надпись вклейка " + displayId + " " + t.getClass().getSimpleName());
            return false;
        }
    }

    private static boolean addWindows(Context ctx, String text, java.util.HashSet<Integer> skip) {
        Tr.attach(ctx);
        boolean any = false;
        try {
            android.hardware.display.DisplayManager manager =
                    (android.hardware.display.DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
            if (manager == null) {
                return false;
            }
            Display[] all = manager.getDisplays();
            if (all == null) {
                return false;
            }
            for (int i = 0; i < all.length; i++) {
                Display display = all[i];
                if (display == null || display.getState() != Display.STATE_ON) {
                    continue;
                }
                if (skip != null && skip.contains(Integer.valueOf(display.getDisplayId()))) {
                    continue;
                }
                if (addWindow(ctx, text, display)) {
                    any = true;
                }
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " надпись окна " + t.getClass().getSimpleName());
        }
        return any;
    }

    private static boolean addWindow(Context ctx, String text, Display display) {
        Tr.attach(ctx);
        Context shown = ctx;
        try {
            shown = ctx.createDisplayContext(display);
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                shown = shown.createWindowContext(display, 2020, null);
            } else if (android.os.Build.VERSION.SDK_INT >= 30) {
                shown = shown.createWindowContext(2020, null);
            }
        } catch (Throwable ignored) {
        }
        android.view.WindowManager wm = (android.view.WindowManager) shown.getSystemService(Context.WINDOW_SERVICE);
        if (wm == null) {
            return false;
        }
        int[] types = {2020, 2010, 2038, 2006, 2003};
        float density = shown.getResources().getDisplayMetrics().density;
        for (int i = 0; i < types.length; i++) {
            final android.widget.TextView view = bubble(shown, text);
            try {
                android.view.WindowManager.LayoutParams lp = new android.view.WindowManager.LayoutParams(
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                        types[i],
                        android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                                | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                                | android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
                        android.graphics.PixelFormat.TRANSLUCENT);
                lp.gravity = plateGravity();
                lp.y = plateOffset(density);
                lp.setTitle("s1p-toast");
                try {
                    lp.getClass().getMethod("setTrustedOverlay").invoke(lp);
                } catch (Throwable ignored) {
                }
                wm.addView(view, lp);
                plate = view;
                plateWm = wm;
                final android.view.WindowManager closer = wm;
                int hold = plateMs();
                view.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (plate == view) {
                            hidePlate();
                        } else {
                            try {
                                closer.removeView(view);
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                }, hold);
                XposedBridge.log(TAG + " надпись тип " + types[i] + " экран=" + display.getDisplayId());
                return true;
            } catch (Throwable t) {
                XposedBridge.log(TAG + " тип " + types[i] + " экран=" + display.getDisplayId()
                        + " " + t.getClass().getSimpleName());
            }
        }
        return false;
    }

    /** Две кнопки, когда запасной VPN тоже не достучался. Вызывать не с главного потока. */
    public static String offer(Context ctx, String text) {
        Tr.attach(ctx);
        choicePick = "";
        final Context host = ctx;
        final String line = text == null ? "" : text;
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                showChoice(host, line);
            }
        });
        long until = android.os.SystemClock.uptimeMillis() + 60000L;
        synchronized (CHOICE_LOCK) {
            while (choicePick.length() == 0 && android.os.SystemClock.uptimeMillis() < until) {
                try {
                    CHOICE_LOCK.wait(300L);
                } catch (InterruptedException ignored) {
                    break;
                }
            }
        }
        final String pick = choicePick;
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                hideChoice();
            }
        });
        return pick;
    }

    private static void pick(String value) {
        choicePick = value == null ? "" : value;
        synchronized (CHOICE_LOCK) {
            CHOICE_LOCK.notifyAll();
        }
    }

    private static void hideChoice() {
        for (int i = choiceViews.size() - 1; i >= 0; i--) {
            View view = choiceViews.get(i);
            try {
                if (view.getParent() instanceof android.view.ViewGroup) {
                    ((android.view.ViewGroup) view.getParent()).removeView(view);
                } else if (view.getParent() instanceof android.view.WindowManager) {
                    ((android.view.WindowManager) view.getParent()).removeView(view);
                }
            } catch (Throwable ignored) {
            }
            try {
                android.view.WindowManager wm = (android.view.WindowManager)
                        view.getContext().getSystemService(Context.WINDOW_SERVICE);
                if (wm != null && view.isAttachedToWindow()) {
                    wm.removeView(view);
                }
            } catch (Throwable ignored) {
            }
        }
        choiceViews.clear();
    }

    private static void showChoice(Context ctx, String text) {
        Tr.attach(ctx);
        hideChoice();
        if (ctx == null) {
            pick("later");
            return;
        }
        boolean shown = false;
        try {
            android.hardware.display.DisplayManager manager =
                    (android.hardware.display.DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
            Display[] all = manager == null ? null : manager.getDisplays();
            if (all != null) {
                for (int i = 0; i < all.length; i++) {
                    if (all[i] != null && all[i].getState() == Display.STATE_ON && addChoice(ctx, text, all[i])) {
                        shown = true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (!shown) {
            pick("later");
        }
    }

    private static boolean addChoice(Context ctx, String text, Display display) {
        Tr.attach(ctx);
        Context shown = ctx;
        try {
            shown = ctx.createDisplayContext(display);
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                shown = shown.createWindowContext(display, 2038, null);
            }
        } catch (Throwable ignored) {
        }
        android.view.WindowManager wm = (android.view.WindowManager) shown.getSystemService(Context.WINDOW_SERVICE);
        if (wm == null) {
            return false;
        }
        float density = shown.getResources().getDisplayMetrics().density;
        android.widget.LinearLayout box = new android.widget.LinearLayout(shown);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(Math.round(16f * density), Math.round(14f * density),
                Math.round(16f * density), Math.round(12f * density));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        int[] ink = plateInk();
        bg.setColor(ink[0]);
        bg.setCornerRadius(20f * density);
        bg.setStroke(Math.max(1, Math.round(density)), ink[2]);
        box.setBackground(bg);
        android.widget.TextView title = new android.widget.TextView(shown);
        String head = text == null ? "" : text;
        String advice = "";
        int cut = head.indexOf("Что можно");
        if (cut > 0) {
            advice = head.substring(cut).trim();
            head = head.substring(0, cut).trim();
        }
        title.setText(head);
        title.setTextColor(ink[1]);
        title.setTextSize(16);
        title.setGravity(android.view.Gravity.CENTER);
        box.addView(title);
        if (advice.length() > 0) {
            android.widget.TextView body = new android.widget.TextView(shown);
            body.setText(advice);
            body.setTextColor(ink[1]);
            body.setTextSize(14);
            body.setPadding(0, Math.round(8f * density), 0, 0);
            android.widget.ScrollView scroll = new android.widget.ScrollView(shown);
            scroll.addView(body);
            android.widget.LinearLayout.LayoutParams scrollLp = new android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            scrollLp.height = Math.round(220f * density);
            scrollLp.topMargin = Math.round(6f * density);
            box.addView(scroll, scrollLp);
        }
        android.widget.LinearLayout row = new android.widget.LinearLayout(shown);
        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        android.widget.Button later = choiceButton(shown, Tr.t("Попытаться позже"), ink);
        android.widget.Button open = choiceButton(shown, Tr.t("Всё равно открыть"), ink);
        later.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                pick("later");
            }
        });
        open.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                pick("open");
            }
        });
        int buttonH = Math.round(52f * density);
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(0, buttonH, 1f);
        lp.topMargin = Math.round(10f * density);
        android.widget.LinearLayout.LayoutParams gap = new android.widget.LinearLayout.LayoutParams(0, buttonH, 1f);
        gap.topMargin = lp.topMargin;
        gap.leftMargin = Math.round(8f * density);
        row.addView(later, lp);
        row.addView(open, gap);
        box.addView(row);
        int[] types = {2038, 2020, 2010, 2003};
        for (int i = 0; i < types.length; i++) {
            try {
                int screen = shown.getResources().getDisplayMetrics().widthPixels;
                int width = Math.min(Math.round(420f * density), Math.max(Math.round(280f * density), screen - Math.round(24f * density)));
                android.view.WindowManager.LayoutParams params = new android.view.WindowManager.LayoutParams(
                        width,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                        types[i],
                        android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                                | android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
                        android.graphics.PixelFormat.TRANSLUCENT);
                params.gravity = android.view.Gravity.CENTER;
                params.setTitle("s1p-choice");
                try {
                    params.getClass().getMethod("setTrustedOverlay").invoke(params);
                } catch (Throwable ignored) {
                }
                wm.addView(box, params);
                choiceViews.add(box);
                XposedBridge.log(TAG + " выбор тип " + types[i] + " экран=" + display.getDisplayId());
                return true;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    private static android.widget.Button choiceButton(Context ctx, String text, int[] ink) {
        Tr.attach(ctx);
        android.widget.Button button = new android.widget.Button(ctx);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(ink[1]);
        button.setTextSize(13);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(Math.round(52f * ctx.getResources().getDisplayMetrics().density));
        button.setSingleLine(false);
        button.setMaxLines(2);
        button.setGravity(android.view.Gravity.CENTER);
        button.setIncludeFontPadding(false);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0x33FFFFFF);
        bg.setCornerRadius(16f * ctx.getResources().getDisplayMetrics().density);
        button.setBackground(bg);
        return button;
    }

    private static boolean stickLargest(Context ctx, String text) {
        Tr.attach(ctx);
        try {
            Class<?> global = Class.forName("android.view.WindowManagerGlobal");
            Object inst = global.getMethod("getInstance").invoke(null);
            java.lang.reflect.Field field = global.getDeclaredField("mViews");
            field.setAccessible(true);
            Object raw = field.get(inst);
            if (!(raw instanceof List)) {
                return false;
            }
            List<?> views = (List<?>) raw;
            android.view.ViewGroup best = null;
            int bestArea = 0;
            for (int i = 0; i < views.size(); i++) {
                Object item = views.get(i);
                if (!(item instanceof android.view.ViewGroup)) {
                    continue;
                }
                android.view.ViewGroup group = (android.view.ViewGroup) item;
                if (!group.isShown() || group.getWindowToken() == null) {
                    continue;
                }
                int area = group.getWidth() * group.getHeight();
                if (area > bestArea) {
                    bestArea = area;
                    best = group;
                }
            }
            if (best == null || best.getWidth() < 200 || best.getHeight() < 200) {
                return false;
            }
            best.setClipChildren(false);
            best.setClipToPadding(false);
            final android.widget.TextView view = bubble(best.getContext(), text);
            final android.view.ViewGroup parent = best;
            parent.addView(view, new android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
            view.bringToFront();
            view.post(new Runnable() {
                @Override
                public void run() {
                    float density = parent.getResources().getDisplayMetrics().density;
                    float y = parent.getHeight() - view.getHeight() - 96f * density;
                    if (y < 0f) {
                        y = 0f;
                    }
                    view.setTranslationX((parent.getWidth() - view.getWidth()) / 2f);
                    view.setTranslationY(y);
                }
            });
            view.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        parent.removeView(view);
                    } catch (Throwable ignored) {
                    }
                }
            }, 2800L);
            XposedBridge.log(TAG + " надпись на окне " + best.getWidth() + "x" + best.getHeight());
            return true;
        } catch (Throwable t) {
            XposedBridge.log(TAG + " надпись окно " + t.getClass().getSimpleName());
            return false;
        }
    }

    private static boolean paint(Context ctx, String text) {
        Tr.attach(ctx);
        try {
            Class<?> global = Class.forName("android.view.WindowManagerGlobal");
            Object inst = global.getMethod("getInstance").invoke(null);
            java.lang.reflect.Field field = global.getDeclaredField("mViews");
            field.setAccessible(true);
            Object raw = field.get(inst);
            if (!(raw instanceof List)) {
                return false;
            }
            List<?> views = (List<?>) raw;
            View host = null;
            for (int i = views.size() - 1; i >= 0; i--) {
                Object item = views.get(i);
                if (item instanceof View && ((View) item).getWindowToken() != null) {
                    host = (View) item;
                    if (host.isShown()) {
                        break;
                    }
                }
            }
            if (!(host instanceof android.view.ViewGroup)) {
                return overlay(ctx, text);
            }
            android.view.ViewGroup root = (android.view.ViewGroup) host;
            android.widget.TextView view = bubble(root.getContext(), text);
            float density = root.getResources().getDisplayMetrics().density;
            int pad = Math.round(16f * density);
            root.addView(view, new android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
            final android.view.ViewGroup parent = root;
            view.post(new Runnable() {
                @Override
                public void run() {
                    float y = parent.getHeight() - view.getHeight() - pad * 6f;
                    if (y < pad) {
                        y = pad;
                    }
                    view.setTranslationX((parent.getWidth() - view.getWidth()) / 2f);
                    view.setTranslationY(y);
                }
            });
            view.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        parent.removeView(view);
                    } catch (Throwable ignored) {
                        }
                    }
            }, 2800L);
            return true;
        } catch (Throwable t) {
            XposedBridge.log(TAG + " надпись " + t.getClass().getSimpleName());
            return overlay(ctx, text);
        }
    }

    private static boolean overlay(Context ctx, String text) {
        Tr.attach(ctx);
        try {
            android.view.WindowManager wm = (android.view.WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
            if (wm == null) {
                return false;
            }
            android.widget.TextView view = bubble(ctx, text);
            int type = 2038;
            android.view.WindowManager.LayoutParams lp = new android.view.WindowManager.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                    type,
                    android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    android.graphics.PixelFormat.TRANSLUCENT);
            lp.gravity = android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL;
            lp.y = Math.round(96f * ctx.getResources().getDisplayMetrics().density);
            lp.setTitle("s1p-toast");
            wm.addView(view, lp);
            view.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        wm.removeView(view);
                    } catch (Throwable ignored) {
                    }
                }
            }, 2800L);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static android.widget.TextView bubble(Context ctx, String text) {
        Tr.attach(ctx);
        android.widget.TextView view = new android.widget.TextView(ctx);
        view.setText(text);
        view.setGravity(android.view.Gravity.CENTER);
        view.setTextAlignment(android.view.View.TEXT_ALIGNMENT_CENTER);
        int[] ink = plateInk();
        if (ownColor != 0) {
            ink[1] = ownColor;
        }
        view.setTextColor(ink[1]);
        int sp = 15;
        if (ownSize > 0) {
            sp = ownSize;
        } else {
            try {
                sp = Integer.parseInt(LiveFlag.get("plate_size", "15"));
            } catch (Throwable ignored) {
            }
        }
        if (sp < 11) {
            sp = 11;
        }
        if (sp > 28) {
            sp = 28;
        }
        view.setTextSize(sp);
        int style = 0;
        if (ownSize < 0 && "1".equals(LiveFlag.get("plate_bold", "0"))) {
            style |= android.graphics.Typeface.BOLD;
        }
        if (ownItalic == 1) {
            style |= android.graphics.Typeface.ITALIC;
        }
        if (style != 0) {
            view.setTypeface(android.graphics.Typeface.defaultFromStyle(style));
        }
        String stroke = LiveFlag.get("plate_ink", "0");
        if (!"0".equals(stroke)) {
            view.getPaint().setStyle(android.graphics.Paint.Style.FILL_AND_STROKE);
            view.getPaint().setStrokeWidth("2".equals(stroke) ? 1.6f : 0.7f);
        }
        float density = ctx.getResources().getDisplayMetrics().density;
        int pad = Math.round(16f * density);
        view.setPadding(pad, pad / 2, pad, pad / 2);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(ink[0]);
        float radius = 20f;
        String round = LiveFlag.get("plate_round", "20");
        if ("8".equals(round)) {
            radius = 8f;
        } else if ("28".equals(round)) {
            radius = 28f;
        }
        bg.setCornerRadius(radius * density);
        if (!"0".equals(LiveFlag.get("plate_frame", "1"))) {
            bg.setStroke(Math.max(1, Math.round(density)), ink[2]);
        }
        view.setBackground(bg);
        view.setElevation(24f * density);
        return view;
    }

    /** Фон, текст, цвет рамки. */
    private static int[] plateInk() {
        String look = ownLook != null && ownLook.length() > 0 ? ownLook : LiveFlag.get("plate_look", "dark");
        if ("light".equals(look)) {
            return new int[]{0xF5F5F5F5, 0xFF1A1A1A, 0xFF8A8A8A};
        }
        if ("graphite".equals(look)) {
            return new int[]{0xF2333844, 0xFFE8EEF7, 0xFF9AA6B8};
        }
        if ("blue".equals(look)) {
            return new int[]{0xF21D4E89, 0xFFFFFFFF, 0xFFB9D4FF};
        }
        if ("green".equals(look)) {
            return new int[]{0xF2163D2E, 0xFFE7F6EC, 0xFF8FCBAA};
        }
        if ("red".equals(look)) {
            return new int[]{0xF26B2430, 0xFFFFFFFF, 0xFFFFB4BE};
        }
        if ("amber".equals(look)) {
            return new int[]{0xF24A3412, 0xFFFFF4D6, 0xFFFFD58A};
        }
        return new int[]{0xF21C1C1C, 0xFFFFFFFF, 0x99FFFFFF};
    }

    private static String labelOf(Context ctx, String pkg) {
        Tr.attach(ctx);
        if (ctx == null || pkg == null || pkg.length() == 0) {
            return pkg == null ? "" : pkg;
        }
        try {
            PackageManager pm = ctx.getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            CharSequence name = pm.getApplicationLabel(info);
            if (name != null && name.toString().trim().length() > 0) {
                return name.toString();
            }
        } catch (Throwable ignored) {
        }
        return pkg;
    }

    private static void dropCard(Context ctx, String pkg) {
        Tr.attach(ctx);
        forgetTasks(pkg);
        nudge(ctx);
    }

    private static void nudge(Context ctx) {
        Tr.attach(ctx);
        if (ctx == null) {
            return;
        }
        try {
            Class<?> launcherClass = Class.forName("com.android.launcher3.Launcher");
            Object launcher = null;
            java.lang.reflect.Method[] methods = launcherClass.getMethods();
            for (int i = 0; i < methods.length; i++) {
                if (!"getLauncher".equals(methods[i].getName()) || methods[i].getParameterTypes().length != 1) {
                    continue;
                }
                launcher = methods[i].invoke(null, ctx);
                break;
            }
            if (launcher == null) {
                return;
            }
            Object panel = null;
            try {
                panel = launcher.getClass().getMethod("getOverviewPanel").invoke(launcher);
            } catch (Throwable ignored) {
            }
            if (panel == null) {
                return;
            }
            java.lang.reflect.Method[] panelMethods = panel.getClass().getMethods();
            for (int i = 0; i < panelMethods.length; i++) {
                String name = panelMethods[i].getName();
                if (panelMethods[i].getParameterTypes().length != 0) {
                    continue;
                }
                if ("reload".equals(name) || "reset".equals(name) || "onRecentTasksChanged".equals(name)) {
                    panelMethods[i].invoke(panel);
                }
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " карточка " + t.getClass().getSimpleName());
        }
    }

    private static boolean heard;

    private static void hear(Context ctx) {
        Tr.attach(ctx);
        if (heard || ctx == null) {
            return;
        }
        heard = true;
        try {
            IntentFilter filter = new IntentFilter(TOAST);
            filter.addAction(QsLabels.REFRESH);
            ctx.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) {
                        return;
                    }
                    if (QsLabels.REFRESH.equals(intent.getAction())) {
                        PrefsBus.take(intent);
                        return;
                    }
                    if (systemContext == null) {
                        return;
                    }
                    String text = intent.getStringExtra("text");
                    String pkg = intent.getStringExtra("pkg");
                    int display = intent.getIntExtra("display", Display.INVALID_DISPLAY);
                    if (pkg != null && pkg.length() > 0) {
                        forgetTasks(pkg);
                    }
                    if (text != null && text.length() > 0) {
                        showWindow(context, text, display);
                    }
                }
            }, filter, Context.RECEIVER_EXPORTED);
        } catch (Throwable t) {
            heard = false;
            XposedBridge.log(TAG + " тост не встал " + t.getClass().getSimpleName());
        }
    }

    private static void forgetTasks(String pkg) {
        try {
            Class<?> atmClass = Class.forName("android.app.ActivityTaskManager");
            Object atm = atmClass.getMethod("getService").invoke(null);
            int user = 0;
            try {
                user = ((Integer) Class.forName("android.os.UserHandle").getMethod("myUserId").invoke(null)).intValue();
            } catch (Throwable ignored) {
            }
            Object raw = null;
            try {
                raw = de.robv.android.xposed.XposedHelpers.callMethod(atm, "getRecentTasks", Integer.valueOf(40), Integer.valueOf(0), Integer.valueOf(user));
            } catch (Throwable ignored) {
            }
            if (raw == null) {
                return;
            }
            List<?> tasks;
            if (raw instanceof List) {
                tasks = (List<?>) raw;
            } else {
                try {
                    Object list = raw.getClass().getMethod("getList").invoke(raw);
                    if (!(list instanceof List)) {
                        return;
                    }
                    tasks = (List<?>) list;
                } catch (Throwable t) {
                    return;
                }
            }
            for (int i = 0; i < tasks.size(); i++) {
                Object task = tasks.get(i);
                if (!pkg.equals(componentPackage(task))) {
                    continue;
                }
                int id = intField(task, "taskId", -1);
                if (id < 0) {
                    id = intField(task, "persistentId", -1);
                }
                if (id < 0) {
                    continue;
                }
                try {
                    de.robv.android.xposed.XposedHelpers.callMethod(atm, "removeTask", Integer.valueOf(id));
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " недавние " + t.getClass().getSimpleName());
        }
    }

    private static void banner(Context ctx, int display, String text) {
        Tr.attach(ctx);
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                try {
                    Context shown = ctx;
                    if (display != Display.INVALID_DISPLAY && display >= 0) {
                        DisplayManager manager = (DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
                        Display screen = manager == null ? null : manager.getDisplay(display);
                        if (screen != null) {
                            shown = ctx.createDisplayContext(screen);
                        }
                    }
                    android.view.WindowManager wm = (android.view.WindowManager) shown.getSystemService(Context.WINDOW_SERVICE);
                    android.widget.TextView view = new android.widget.TextView(shown);
                    view.setText(text);
                    view.setTextColor(0xFFFFFFFF);
                    view.setTextSize(15f);
                    int pad = Math.round(14f * shown.getResources().getDisplayMetrics().density);
                    view.setPadding(pad, pad / 2, pad, pad / 2);
                    android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
                    bg.setColor(0xF0242424);
                    bg.setCornerRadius(pad);
                    view.setBackground(bg);
                    android.view.WindowManager.LayoutParams lp = new android.view.WindowManager.LayoutParams(
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                            2020,
                            android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                    | android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                            android.graphics.PixelFormat.TRANSLUCENT);
                    lp.gravity = android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL;
                    lp.y = pad * 4;
                    lp.setTitle("s1p-toast");
                    wm.addView(view, lp);
                    view.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                wm.removeView(view);
                            } catch (Throwable ignored) {
                            }
                        }
                    }, 2600L);
                } catch (Throwable first) {
                    XposedBridge.log(TAG + " окно " + first.getClass().getSimpleName());
                }
            }
        });
    }

    private static boolean tryForceStop(Context ctx, String pkg) {
        Tr.attach(ctx);
        if (ctx == null || pkg.length() == 0) {
            return false;
        }
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                XposedHelpers.callMethod(am, "forceStopPackage", pkg);
                return true;
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " forceStop " + t.getClass().getSimpleName());
        }
        try {
            Class<?> manager = Class.forName("android.app.ActivityManager");
            Object service = manager.getMethod("getService").invoke(null);
            int user = 0;
            try {
                user = (Integer) Class.forName("android.os.UserHandle").getMethod("myUserId").invoke(null);
            } catch (Throwable ignored) {
            }
            XposedHelpers.callMethod(service, "forceStopPackage", pkg, Integer.valueOf(user));
            return true;
        } catch (Throwable t) {
            XposedBridge.log(TAG + " forceStop binder " + t.getClass().getSimpleName());
        }
        return false;
    }

    /** Только root модуля. Binder forceStop с системного сервера вешает телефон. */
    private static void stopLater(Context ctx, int displayId, String pkg) {
        Tr.attach(ctx);
        final Context host = ctx == null ? anyContext() : ctx;
        if (host == null) {
            return;
        }
        final String safe = RootCmd.clean(pkg);
        if (safe.length() > 0 && shielded(host, safe)) {
            XposedBridge.log(TAG + " пакет=" + safe + " в белом списке, не закрываю");
            return;
        }
        if (safe.length() > 0) {
            askModule(host, safe, displayId);
        } else {
            askFront(host, displayId);
        }
    }

    private static void askFront(Context ctx, int displayId) {
        Tr.attach(ctx);
        if (ctx == null) {
            return;
        }
        try {
            Intent intent = new Intent(RootCmd.ACTION);
            intent.setPackage("ru.nickstokes215.settings1plus");
            intent.putExtra("kind", "front");
            intent.putExtra("display", displayId);
            intent.addFlags(0x00000020);
            ctx.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
    }

    public static boolean blocked(Context ctx, String pkg) {
        Tr.attach(ctx);
        String raw = "";
        if (ctx != null) {
            raw = TargetStore.get(ctx, KEY_PKGS, "");
        }
        if (raw.length() == 0) {
            raw = LiveFlag.get(KEY_PKGS, "");
        }
        return shieldedList(ctx, pkg, raw);
    }

    private static void askModule(Context ctx, String pkg, int displayId) {
        Tr.attach(ctx);
        if (ctx == null) {
            return;
        }
        String safe = RootCmd.clean(pkg);
        if (safe.length() == 0) {
            return;
        }
        try {
            Intent intent = new Intent(RootCmd.ACTION);
            intent.setPackage("ru.nickstokes215.settings1plus");
            intent.putExtra("kind", "stop");
            intent.putExtra("pkg", safe);
            intent.putExtra("display", displayId);
            intent.addFlags(0x00000020);
            ctx.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
    }

    private static String topPackage(Context ctx, int displayId) {
        Tr.attach(ctx);
        String fromTask = taskPackage(displayId);
        if (fromTask.length() > 0) {
            return fromTask;
        }
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) {
                return "";
            }
            List<ActivityManager.RunningAppProcessInfo> processes = am.getRunningAppProcesses();
            if (processes == null) {
                return "";
            }
            for (int i = 0; i < processes.size(); i++) {
                ActivityManager.RunningAppProcessInfo info = processes.get(i);
                if (info.importance != ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) {
                    continue;
                }
                String name = info.processName == null ? "" : info.processName;
                int colon = name.indexOf(':');
                if (colon > 0) {
                    name = name.substring(0, colon);
                }
                String low = name.toLowerCase(java.util.Locale.ROOT);
                if (name.length() == 0 || "android".equals(name) || low.contains("systemui") || low.contains("launcher")) {
                    continue;
                }
                return name;
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " процессы " + t.getClass().getSimpleName());
        }
        return "";
    }

    private static boolean shellPkg(String pkg) {
        String low = pkg.toLowerCase(Locale.ROOT);
        return low.contains("systemui") || low.contains("launcher") || "android".equals(pkg)
                || "ru.nickstokes215.settings1plus".equals(pkg);
    }

    /** Сфокусированная задача именно этого displayId. Экземпляр контроллера не хранится. */
    private static String taskPackage(int displayId) {
        try {
            Class<?> atmClass = Class.forName("android.app.ActivityTaskManager");
            Object atm = atmClass.getMethod("getService").invoke(null);
            Method all = null;
            Method[] methods = atm.getClass().getMethods();
            for (int i = 0; i < methods.length; i++) {
                if ("getAllRootTaskInfos".equals(methods[i].getName()) && methods[i].getParameterTypes().length == 0) {
                    all = methods[i];
                    break;
                }
            }
            if (all == null) {
                return runningTask(atm);
            }
            Object raw = all.invoke(atm);
            if (!(raw instanceof List)) {
                return "";
            }
            List<?> tasks = (List<?>) raw;
            String focusedHere = "";
            String visibleHere = "";
            long visibleAt = Long.MIN_VALUE;
            String focusedAny = "";
            for (int i = 0; i < tasks.size(); i++) {
                Object task = tasks.get(i);
                if (task == null) {
                    continue;
                }
                String pkg = componentPackage(task);
                if (pkg.length() == 0 || shellPkg(pkg)) {
                    continue;
                }
                int taskDisplay = intField(task, "displayId", Display.INVALID_DISPLAY);
                boolean focused = boolField(task, "isFocused") || boolField(task, "focused");
                boolean visible = boolField(task, "isVisible") || boolField(task, "visible");
                long active = longField(task, "lastActiveTime");
                if (focused && (displayId == Display.INVALID_DISPLAY || taskDisplay == displayId) && focusedHere.length() == 0) {
                    focusedHere = pkg;
                }
                if (focused && focusedAny.length() == 0) {
                    focusedAny = pkg;
                }
                if (visible && displayId != Display.INVALID_DISPLAY && taskDisplay == displayId && active >= visibleAt) {
                    visibleAt = active;
                    visibleHere = pkg;
                }
            }
            if (focusedHere.length() > 0) {
                return focusedHere;
            }
            if (visibleHere.length() > 0) {
                return visibleHere;
            }
            if (displayId == Display.INVALID_DISPLAY) {
                return focusedAny;
            }
            String listed = runningTask(atm);
            if (listed.length() > 0) {
                return listed;
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " задачи " + t.getClass().getSimpleName());
        }
        return "";
    }

    private static String runningTask(Object atm) {
        if (atm == null) {
            return "";
        }
        try {
            Method found = null;
            Method[] methods = atm.getClass().getMethods();
            for (int i = 0; i < methods.length; i++) {
                Class<?>[] params = methods[i].getParameterTypes();
                if ("getTasks".equals(methods[i].getName()) && params.length >= 1 && params[0] == int.class) {
                    found = methods[i];
                    break;
                }
            }
            if (found == null) {
                return "";
            }
            Object raw;
            int count = found.getParameterTypes().length;
            if (count == 1) {
                raw = found.invoke(atm, Integer.valueOf(4));
            } else if (count == 2) {
                raw = found.invoke(atm, Integer.valueOf(4), Boolean.FALSE);
            } else {
                raw = found.invoke(atm, Integer.valueOf(4), Boolean.FALSE, Boolean.FALSE);
            }
            if (!(raw instanceof List)) {
                return "";
            }
            List<?> tasks = (List<?>) raw;
            for (int i = 0; i < tasks.size(); i++) {
                String pkg = componentPackage(tasks.get(i));
                if (pkg.length() == 0) {
                    continue;
                }
                String low = pkg.toLowerCase(java.util.Locale.ROOT);
                if (low.contains("systemui") || low.contains("launcher") || "android".equals(pkg)) {
                    continue;
                }
                return pkg;
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String componentPackage(Object task) {
        String[] fields = {"topActivity", "realActivity", "baseActivity", "origActivity"};
        for (int i = 0; i < fields.length; i++) {
            try {
                Object value = XposedHelpers.getObjectField(task, fields[i]);
                if (value instanceof ComponentName) {
                    String pkg = ((ComponentName) value).getPackageName();
                    if (pkg != null && pkg.length() > 0) {
                        return pkg;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return "";
    }

    private static boolean shielded(Context ctx, String pkg) {
        Tr.attach(ctx);
        if (pkg == null || pkg.length() == 0 || "android".equals(pkg)) {
            return true;
        }
        String low = pkg.toLowerCase(Locale.ROOT);
        if (low.contains("systemui") || "com.android.launcher".equals(pkg)
                || "com.android.launcher3".equals(pkg) || "com.oplus.launcher".equals(pkg)
                || "com.google.android.apps.nexuslauncher".equals(pkg)) {
            return true;
        }
        if (pkg.equals(launcherPackage(ctx)) || pkg.equals(imePackage(ctx))) {
            return true;
        }
        if (low.contains("inputmethod") || low.endsWith(".ime")) {
            return true;
        }
        return listed(LiveFlag.get(KEY_PKGS, ""), pkg);
    }

    private static boolean shieldedList(Context ctx, String pkg, String raw) {
        Tr.attach(ctx);
        if (pkg == null || pkg.length() == 0 || "android".equals(pkg)) {
            return true;
        }
        String low = pkg.toLowerCase(Locale.ROOT);
        if (low.contains("systemui") || "com.android.launcher".equals(pkg)
                || "com.android.launcher3".equals(pkg) || "com.oplus.launcher".equals(pkg)
                || "com.google.android.apps.nexuslauncher".equals(pkg)) {
            return true;
        }
        if (pkg.equals(launcherPackage(ctx)) || pkg.equals(imePackage(ctx))) {
            return true;
        }
        if (low.contains("inputmethod") || low.endsWith(".ime")) {
            return true;
        }
        return listed(raw, pkg);
    }

    private static boolean listed(String raw, String pkg) {
        if (raw == null || raw.trim().length() == 0) {
            return false;
        }
        String[] parts = raw.split("[,;\\s]+");
        for (int i = 0; i < parts.length; i++) {
            if (pkg.equals(parts[i].trim())) {
                return true;
            }
        }
        return false;
    }

    private static String launcherPackage(Context ctx) {
        Tr.attach(ctx);
        if (ctx == null) {
            return "";
        }
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_HOME);
            ResolveInfo info = ctx.getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
            if (info != null && info.activityInfo != null && info.activityInfo.packageName != null) {
                return info.activityInfo.packageName;
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String imePackage(Context ctx) {
        Tr.attach(ctx);
        if (ctx == null) {
            return "";
        }
        try {
            String component = Settings.Secure.getString(ctx.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            if (component != null) {
                int slash = component.indexOf('/');
                if (slash > 0) {
                    return component.substring(0, slash);
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static void toast(Context ctx, int displayId, String pkg) {
        Tr.attach(ctx);
        final Context host = ctx;
        final String label = labelOf(ctx, pkg);
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                String text = toastText(host, label);
                say(host, text);
            }
        });
    }

    private static String toastText(Context ctx, String label) {
        Tr.attach(ctx);
        try {
            Context mod = ctx.createPackageContext("ru.nickstokes215.settings1plus", Context.CONTEXT_IGNORE_SECURITY);
            int id = mod.getResources().getIdentifier("kill_back_toast", "string", "ru.nickstokes215.settings1plus");
            if (id != 0) {
                return mod.getResources().getString(id, label);
            }
        } catch (Throwable ignored) {
        }
        return Tr.t("Приложение ") + label + Tr.t(" закрыто.");
    }

    public static boolean wanted() {
        return on();
    }

    /** Клавиша «Назад» из кнопок навигации. Короткое нажатие не съедается. */
    public static void noteDown() {
        noteDown(Display.DEFAULT_DISPLAY);
    }

    public static void noteDown(int displayId) {
        if (!on()) {
            return;
        }
        arm(displayId, Tr.t("клавиша назад"));
    }

    public static void noteUp() {
        disarm();
    }

    private static boolean on() {
        String back = LiveFlag.get("nav_back_hold", "none");
        if ("kill".equals(back)) {
            return true;
        }
        if (back.length() > 0 && !"none".equals(back) && !"pass".equals(back)) {
            return false;
        }
        return "1".equals(LiveFlag.get(KEY_ON, "0"));
    }

    private static int holdMs() {
        try {
            int value = Integer.parseInt(LiveFlag.get(KEY_MS, "300"));
            if (value < 200) {
                return 200;
            }
            if (value > 2000) {
                return 2000;
            }
            return value;
        } catch (Throwable t) {
            return 300;
        }
    }

    private static Context anyContext() {
        if (systemContext != null) {
            return systemContext;
        }
        return systemContext();
    }

    private static Context systemContext() {
        try {
            Class<?> threadClass = Class.forName("android.app.ActivityThread");
            Object thread = threadClass.getMethod("currentActivityThread").invoke(null);
            if (thread != null) {
                try {
                    Object system = threadClass.getMethod("getSystemContext").invoke(thread);
                    if (system instanceof Context) {
                        return (Context) system;
                    }
                } catch (Throwable ignored) {
                }
            }
            Object app = threadClass.getMethod("currentApplication").invoke(null);
            if (app instanceof Context) {
                return (Context) app;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Context contextOf(XC_MethodHook.MethodHookParam param) {
        if (param.thisObject instanceof View) {
            return ((View) param.thisObject).getContext();
        }
        if (param.thisObject instanceof Context) {
            return (Context) param.thisObject;
        }
        if (param.args != null) {
            for (int i = 0; i < param.args.length; i++) {
                if (param.args[i] instanceof View) {
                    return ((View) param.args[i]).getContext();
                }
            }
        }
        try {
            Object value = XposedHelpers.getObjectField(param.thisObject, "mContext");
            if (value instanceof Context) {
                return (Context) value;
            }
        } catch (Throwable ignored) {
        }
        return anyContext();
    }

    private static int displayOf(XC_MethodHook.MethodHookParam param) {
        if (param.args != null) {
            for (int i = 0; i < param.args.length; i++) {
                if (param.args[i] instanceof KeyEvent) {
                    return eventDisplay(param.args[i]);
                }
                if (param.args[i] instanceof MotionEvent) {
                    return eventDisplay(param.args[i]);
                }
                if (param.args[i] instanceof View) {
                    return displayOfView((View) param.args[i]);
                }
            }
        }
        if (param.thisObject instanceof View) {
            return displayOfView((View) param.thisObject);
        }
        try {
            int value = intField(param.thisObject, "mDisplayId", Display.INVALID_DISPLAY);
            if (value >= 0) {
                return value;
            }
        } catch (Throwable ignored) {
        }
        return Display.INVALID_DISPLAY;
    }

    private static int displayOfView(View view) {
        try {
            Display display = view.getDisplay();
            if (display != null) {
                return display.getDisplayId();
            }
        } catch (Throwable ignored) {
        }
        return Display.INVALID_DISPLAY;
    }

    private static float slop(Context ctx) {
        Tr.attach(ctx);
        float density = 3f;
        try {
            if (ctx != null) {
                density = ctx.getResources().getDisplayMetrics().density;
            }
        } catch (Throwable ignored) {
        }
        return 18f * density;
    }

    private static int eventDisplay(Object event) {
        if (event == null) {
            return Display.INVALID_DISPLAY;
        }
        try {
            Object value = event.getClass().getMethod("getDisplayId").invoke(event);
            if (value instanceof Integer) {
                return (Integer) value;
            }
        } catch (Throwable ignored) {
        }
        return Display.INVALID_DISPLAY;
    }

    private static java.lang.reflect.Field findField(Class<?> type, String name) throws NoSuchFieldException {
        Class<?> cursor = type;
        while (cursor != null) {
            try {
                java.lang.reflect.Field field = cursor.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                cursor = cursor.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static int intField(Object host, String name, int fallback) {
        try {
            return findField(host.getClass(), name).getInt(host);
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static long longField(Object host, String name) {
        try {
            return findField(host.getClass(), name).getLong(host);
        } catch (Throwable t) {
            return 0L;
        }
    }

    private static boolean boolField(Object host, String name) {
        try {
            return findField(host.getClass(), name).getBoolean(host);
        } catch (Throwable t) {
            return false;
        }
    }
}
