package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Статус-бар: размер значков, две строки, оператор, имя Wi-Fi, градусы и старая иконка GPS.
 * Часы и батарея по умолчанию не масштабируются: они уже свои.
 */
public final class StatusBarPlus {

    private static final int TAG = 0x51a71051;
    private static final int WEATHER = 0x51a71053;
    private static final int CARRIER = 0x51a71052;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final java.util.ArrayList<java.lang.ref.WeakReference<ImageView>> GPS_VIEWS =
            new java.util.ArrayList<java.lang.ref.WeakReference<ImageView>>();
    private static boolean hooked;
    private static boolean laying;
    private static volatile boolean islandCapped;
    private static volatile long islandUntil;
    private static java.lang.ref.WeakReference<ViewGroup> lastNotes;
    private static volatile boolean islandLaid;
    private static volatile int widthLaid = Integer.MIN_VALUE;
    private static volatile int laidSig = Integer.MIN_VALUE;
    private static volatile long nextForce;
    private static Bitmap gpsOn;
    private static Bitmap gpsSeek;
    private static boolean gpsBlink;
    private static long gpsFlip;

    private StatusBarPlus() {
    }

    public static void install(ClassLoader loader) {
        if (hooked) {
            return;
        }
        hooked = true;
        try {
            VpnToast.install(loader);
        } catch (Throwable ignored) {
        }
        String[] bars = {
                "com.android.systemui.statusbar.phone.PhoneStatusBarView",
                "com.oplus.systemui.statusbar.phone.PhoneStatusBarView",
                "com.android.systemui.statusbar.phone.fragment.CollapsedStatusBarFragment"
        };
        for (int i = 0; i < bars.length; i++) {
            hookAttach(loader, bars[i]);
        }
        String[] icons = {
                "com.android.systemui.statusbar.phone.NotificationIconContainer",
                "com.android.systemui.statusbar.phone.StatusIconContainer",
                "com.oplus.systemui.statusbar.phone.OplusNotificationIconContainer",
                "com.oplus.systemui.statusbar.phone.OplusStatusIconContainer"
        };
        for (int i = 0; i < icons.length; i++) {
            hookLayout(loader, icons[i]);
        }
        hookIconState(loader, "com.android.systemui.statusbar.StatusBarIconView");
        hookIconState(loader, "com.oplus.systemui.statusbar.phone.OplusStatusBarIconView");
        try {
            XposedBridge.hookAllMethods(ViewGroup.class, "onLayout", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (laying || !(param.thisObject instanceof ViewGroup)) {
                    return;
                }
                String name = param.thisObject.getClass().getName();
                String low = name.toLowerCase(java.util.Locale.ROOT);
                if (low.contains("capsule") || low.contains("seedling") || low.contains("fluid")
                        || low.contains("island") || low.contains("livealert")
                        || low.contains("seeding") || low.contains("fluidcloud")) {
                    islandSeen();
                }
                if (!name.contains("NotificationIcon")) {
                    return;
                }
                if (low.contains("shade") || low.contains("aod") || low.contains("stack")) {
                    return;
                }
                laying = true;
                try {
                    layoutNotes((ViewGroup) param.thisObject);
                } catch (Throwable ignored) {
                } finally {
                    laying = false;
                }
            }
        });
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: общий onLayout не встал, " + t.getClass().getSimpleName());
        }
        hookMaxCount();
        String[] shades = {
                "com.android.systemui.shade.NotificationsQuickSettingsContainer",
                "com.android.systemui.shade.NotificationShadeWindowView",
                "com.android.systemui.shade.NotificationPanelView",
                "com.android.systemui.statusbar.phone.NotificationPanelView",
                "com.oplus.systemui.qs.OplusQSContainerImpl",
                "com.oplus.systemui.shade.OplusNotificationShadeWindowView",
                "com.android.systemui.qs.QuickStatusBarHeader"
        };
        for (int i = 0; i < shades.length; i++) {
            hookShade(loader, shades[i]);
        }
        hookShadeMotion(loader);
        hookShadeTouch(loader);
        XposedBridge.hookAllMethods(ImageView.class, "setImageDrawable", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    if (param.thisObject instanceof ImageView) {
                        gps((ImageView) param.thisObject);
                    }
                } catch (Throwable ignored) {
                }
            }
        });
        XposedBridge.hookAllMethods(TextView.class, "setText", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    if (param.args != null && param.args.length > 0 && param.args[0] instanceof CharSequence) {
                        LockFace.noteTemp(param.args[0].toString());
                    }
                } catch (Throwable ignored) {
                }
            }
        });
        MAIN.post(TICK);
        XposedBridge.log("SettingsPlus: статус-бар слушается");
    }

    private static final Runnable TICK = new Runnable() {
        @Override
        public void run() {
            try {
                if (!stock() && "1".equals(flag("sb_gps_old", "0"))) {
                    long now = android.os.SystemClock.uptimeMillis();
                    if (now - gpsFlip > 450L) {
                        gpsFlip = now;
                        gpsBlink = !gpsBlink;
                        refreshGps();
                    }
                }
            } catch (Throwable ignored) {
            }
            try {
                ViewGroup notes = lastNotes == null ? null : lastNotes.get();
                if (notes != null && notes.isAttachedToWindow() && !stock() && notesCustom(notes)) {
                    boolean island = islandOpen(notes);
                    int bucket = notes.getWidth() / 12;
                    int sig = notesSig(notes);
                    if (island != islandLaid || bucket != widthLaid || sig != laidSig) {
                        pokeNotes();
                    }
                }
            } catch (Throwable ignored) {
            }
            try {
                View bar = lastBar == null ? null : lastBar.get();
                if (bar instanceof ViewGroup) {
                    shiftClock((ViewGroup) bar);
                }
            } catch (Throwable ignored) {
            }
            MAIN.postDelayed(this, 400L);
            try {
                VpnToast.tick(frontContext());
            } catch (Throwable ignored) {
            }
            try {
                hearIsland(frontContext());
            } catch (Throwable ignored) {
            }
            try {
                ViewGroup sys = lastSys == null ? null : lastSys.get();
                if (sys != null && !stock()) {
                    paintRinger(sys);
                }
            } catch (Throwable ignored) {
            }
        }
    };

    private static void hookAttach(ClassLoader loader, String name) {
        try {
            Class<?> clazz = Class.forName(name, false, loader);
            XC_MethodHook hook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof View) {
                        final View view = (View) param.thisObject;
                        view.post(new Runnable() {
                            @Override
                            public void run() {
                                hearPrefs(view.getContext());
                                labels(view);
                            }
                        });
                    }
                }
            };
            XposedBridge.hookAllMethods(clazz, "onAttachedToWindow", hook);
            XposedBridge.hookAllMethods(clazz, "onLayout", hook);
        } catch (Throwable ignored) {
        }
    }

    private static boolean prefsHeard;

    /** Тумблер «все уведомления» должен доходить до шторки сразу, не после перезапуска Интерфейса. */
    private static void hearPrefs(Context ctx) {
        if (prefsHeard || ctx == null) {
            return;
        }
        prefsHeard = true;
        try {
            android.content.IntentFilter filter = new android.content.IntentFilter(QsLabels.REFRESH);
            ctx.registerReceiver(new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(Context context, android.content.Intent intent) {
                    PrefsBus.take(intent);
                    pokeNotes();
                }
            }, filter, Context.RECEIVER_EXPORTED);
        } catch (Throwable t) {
            prefsHeard = false;
        }
    }

    private static void hookLayout(ClassLoader loader, String name) {
        try {
            Class<?> clazz = Class.forName(name, false, loader);
            XposedBridge.hookAllMethods(clazz, "onMeasure", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof ViewGroup)) {
                        return;
                    }
                    ViewGroup group = (ViewGroup) param.thisObject;
                    pullRinger(group);
                    String low = group.getClass().getName().toLowerCase(java.util.Locale.ROOT);
                    if (!low.contains("notif")) {
                        return;
                    }
                    // «Все уведомления, без точки» включает только свой тумблер.
                    // Раньше openLimit звался всегда, и точка не возвращалась.
                    if (!"1".equals(flag("sb_notes_all", "1"))) {
                        return;
                    }
                    openLimit(group);
                    group.setMinimumWidth(Math.max(group.getMinimumWidth(), dp(group, 220)));
                }
            });
            XposedBridge.hookAllMethods(clazz, "onLayout", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (laying || !(param.thisObject instanceof ViewGroup)) {
                        return;
                    }
                    laying = true;
                    try {
                        layoutIcons((ViewGroup) param.thisObject);
                    } catch (Throwable ignored) {
                    } finally {
                        laying = false;
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static volatile float shadeFrac = -1f;
    private static volatile float shadePx = -1f;
    private static volatile boolean shadeClosing;
    private static volatile long closePokeAt;
    private static volatile float shadeDownY = -1f;
    private static final java.util.HashSet<String> SHADE_HOOKED = new java.util.HashSet<String>();

    /**
     * Сворачивание шторки начинается раньше, чем полоса сама просит onLayout.
     * Каждое начало жеста сразу перекладывает значки, не дожидаясь, пока кадр «сам захочет».
     */
    private static void hookShadeMotion(ClassLoader loader) {
        String[] types = {
                "com.android.systemui.shade.NotificationPanelViewController",
                "com.android.systemui.shade.QuickSettingsControllerImpl",
                "com.android.systemui.statusbar.phone.NotificationPanelViewController",
                "com.oplus.systemui.shade.OplusNotificationPanelViewController",
                "com.oplus.systemui.shade.OplusNotificationShadeWindowViewController",
                "com.android.systemui.shade.ShadeExpansionStateManager",
                "com.android.systemui.statusbar.phone.CentralSurfacesImpl",
                "com.android.systemui.shade.ShadeControllerImpl",
                "com.android.systemui.shade.ShadeViewController"
        };
        XC_MethodHook hook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                String name = ((java.lang.reflect.Method) param.method).getName().toLowerCase(java.util.Locale.ROOT);
                boolean close = name.contains("collapse") || name.contains("closing");
                if (close) {
                    kickBar();
                    return;
                }
                if (param.args == null) {
                    return;
                }
                for (int i = 0; i < param.args.length; i++) {
                    noteArg(param.args[i]);
                }
            }
        };
        for (int t = 0; t < types.length; t++) {
            Class<?> clazz;
            try {
                clazz = Class.forName(types[t], false, loader);
            } catch (Throwable ignored) {
                continue;
            }
            Class<?> type = clazz;
            int guard = 0;
            while (type != null && type != Object.class && guard < 6) {
                guard++;
                java.lang.reflect.Method[] methods;
                try {
                    methods = type.getDeclaredMethods();
                } catch (Throwable ignored) {
                    break;
                }
                for (int n = 0; n < methods.length; n++) {
                    String low = methods[n].getName().toLowerCase(java.util.Locale.ROOT);
                    boolean interesting = low.contains("collapse") || low.contains("closing")
                            || low.contains("fraction") || low.contains("expandedheight")
                            || low.contains("panelexpansion") || "onheightupdated".equals(low)
                            || low.contains("updateexpanded");
                    if (!interesting) {
                        continue;
                    }
                    String id = methods[n].getDeclaringClass().getName() + "#" + methods[n].getName()
                            + methods[n].getParameterTypes().length;
                    synchronized (SHADE_HOOKED) {
                        if (!SHADE_HOOKED.add(id)) {
                            continue;
                        }
                    }
                    try {
                        XposedBridge.hookMethod(methods[n], hook);
                    } catch (Throwable ignored) {
                    }
                }
                type = type.getSuperclass();
            }
        }
    }

    /** Доля 0..1 и высота в пикселях ведутся отдельно: их нельзя сравнивать между собой. */
    private static void noteArg(Object arg) {
        if (arg instanceof Float) {
            noteShade(((Float) arg).floatValue());
            return;
        }
        if (arg instanceof Double) {
            noteShade(((Double) arg).floatValue());
            return;
        }
        if (arg == null || arg instanceof Number || arg instanceof String || arg instanceof Boolean) {
            return;
        }
        String[] getters = {"getFraction", "getExpandedHeight"};
        for (int i = 0; i < getters.length; i++) {
            try {
                Object value = arg.getClass().getMethod(getters[i]).invoke(arg);
                if (value instanceof Float) {
                    noteShade(((Float) value).floatValue());
                    return;
                }
                if (value instanceof Double) {
                    noteShade(((Double) value).floatValue());
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            java.lang.reflect.Field field = arg.getClass().getDeclaredField("fraction");
            field.setAccessible(true);
            Object value = field.get(arg);
            if (value instanceof Float) {
                noteShade(((Float) value).floatValue());
            }
        } catch (Throwable ignored) {
        }
    }

    private static void noteShade(float value) {
        if (value >= 0f && value <= 1.05f) {
            float prev = shadeFrac;
            shadeFrac = value;
            if (prev >= 0f && value < prev - 0.008f) {
                shadeClosing = true;
                kickBar();
            } else if (prev >= 0f && value > prev + 0.008f) {
                shadeClosing = false;
            }
            if (value <= 0.02f) {
                shadeClosing = false;
            }
            return;
        }
        if (value > 1.05f) {
            float prev = shadePx;
            shadePx = value;
            if (prev >= 0f && value < prev - 8f) {
                shadeClosing = true;
                kickBar();
            } else if (prev >= 0f && value > prev + 8f) {
                shadeClosing = false;
            }
            if (value < 12f) {
                shadeClosing = false;
            }
        }
    }

    /**
     * Палец поехал вверх по шторке — это уже начало сворачивания,
     * даже если контроллер высоты на этой прошивке называется иначе.
     */
    private static void hookShadeTouch(ClassLoader loader) {
        String[] types = {
                "com.android.systemui.shade.NotificationShadeWindowView",
                "com.android.systemui.shade.NotificationPanelView",
                "com.android.systemui.shade.NotificationsQuickSettingsContainer",
                "com.android.systemui.statusbar.phone.NotificationPanelView",
                "com.oplus.systemui.shade.OplusNotificationShadeWindowView",
                "com.oplus.systemui.qs.OplusQSContainerImpl",
                "com.android.systemui.qs.QuickStatusBarHeader"
        };
        XC_MethodHook touch = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (!(param.thisObject instanceof View) || param.args == null || param.args.length == 0) {
                    return;
                }
                if (!(param.args[0] instanceof android.view.MotionEvent)) {
                    return;
                }
                View view = (View) param.thisObject;
                android.view.MotionEvent ev = (android.view.MotionEvent) param.args[0];
                int act = ev.getActionMasked();
                if (act == android.view.MotionEvent.ACTION_DOWN) {
                    shadeDownY = ev.getRawY();
                    shadeClosing = false;
                    return;
                }
                if (act != android.view.MotionEvent.ACTION_MOVE && act != android.view.MotionEvent.ACTION_UP) {
                    return;
                }
                if (shadeDownY < 0f || shadeClosing) {
                    return;
                }
                if (shadeDownY - ev.getRawY() > dp(view, 10)) {
                    shadeClosing = true;
                    kickBar();
                }
            }
        };
        XC_MethodHook shift = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (!(param.thisObject instanceof View) || param.args == null || param.args.length == 0) {
                    return;
                }
                if (!(param.args[0] instanceof Float)) {
                    return;
                }
                View view = (View) param.thisObject;
                float next = ((Float) param.args[0]).floatValue();
                Object tag = view.getTag(0x51a71093);
                view.setTag(0x51a71093, Float.valueOf(next));
                if (tag instanceof Float && next < ((Float) tag).floatValue() - 6f) {
                    kickBar();
                }
            }
        };
        for (int i = 0; i < types.length; i++) {
            try {
                Class<?> clazz = Class.forName(types[i], false, loader);
                try {
                    XposedBridge.hookAllMethods(clazz, "dispatchTouchEvent", touch);
                } catch (Throwable ignored) {
                }
                try {
                    XposedBridge.hookAllMethods(clazz, "setTranslationY", shift);
                } catch (Throwable ignored) {
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /** Высота контейнера шторки упала — сворачивание уже пошло, значки перекладываются сразу. */
    private static void notePanel(View view) {
        if (view == null) {
            return;
        }
        int h = view.getHeight();
        Object tag = view.getTag(0x51a71092);
        view.setTag(0x51a71092, Integer.valueOf(h));
        if (!(tag instanceof Integer)) {
            return;
        }
        int prev = ((Integer) tag).intValue();
        if (prev > 0 && h < prev - 8) {
            kickBar();
        }
    }

    /** Один тычок на начало жеста. Следующие кадры анимации ставит pokeNotes. */
    private static void kickBar() {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - closePokeAt < 64L) {
            return;
        }
        closePokeAt = now;
        pokeNotes();
        View notes = lastNotes == null ? null : lastNotes.get();
        View sys = lastSys == null ? null : lastSys.get();
        View bar = lastBar == null ? null : lastBar.get();
        askLayout(notes);
        askLayout(sys);
        askLayout(bar);
    }

    private static void askLayout(View view) {
        if (view == null) {
            return;
        }
        view.post(() -> {
            try {
                view.requestLayout();
                view.invalidate();
            } catch (Throwable ignored) {
            }
        });
    }

    private static void hookShade(ClassLoader loader, String name) {
        try {
            Class<?> clazz = Class.forName(name, false, loader);
            XposedBridge.hookAllMethods(clazz, "onLayout", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof View) {
                        View view = (View) param.thisObject;
                        carrierLine(view);
                        notePanel(view);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static boolean stock() {
        return "1".equals(flag("sb_stock", "0"));
    }

    /** Сбрасывает сдвиги, которые модуль уже успел поставить. */
    private static void restore(ViewGroup group) {
        if (group == null) {
            return;
        }
        group.setTranslationX(0f);
        group.setTranslationY(0f);
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            child.setTranslationX(0f);
            child.setTranslationY(0f);
            child.setScaleX(1f);
            child.setScaleY(1f);
        }
    }

    private static void layoutIcons(ViewGroup group) {
        if (stock()) {
            restore(group);
            return;
        }
        boolean notif = group.getClass().getName().toLowerCase(java.util.Locale.ROOT).contains("notif");
        if (notif) {
            layoutNotes(group);
        } else {
            layoutSys(group);
        }
    }

    private static java.lang.ref.WeakReference<View> lastBar;
    private static java.lang.ref.WeakReference<ViewGroup> lastSys;

    /** Свои сдвиги есть только если шкала, две строки, «все уведомления» или закреп реально изменены. */
    private static boolean notesCustom(ViewGroup group) {
        if ("1".equals(flag("sb_notes_all", "1"))) {
            return true;
        }
        if ("1".equals(flag("sb_two", "0")) && !"icons".equals(flag("sb_two_what", "both"))) {
            return true;
        }
        if (Math.abs(pct(flag("sb_note_scale", "100")) - 1f) > 0.01f) {
            return true;
        }
        if (gapOf("sb_note_gap") != 0) {
            return true;
        }
        if (num(flag("sb_note_dx", "0"), 0, -220, 160) != 0) {
            return true;
        }
        if (num(flag("sb_note_dy", "0"), 0, -80, 80) != 0) {
            return true;
        }
        if (num(flag("sb_note_slot", "0"), 0, 0, 40) > 0) {
            return true;
        }
        if (num(flag("sb_shift_y", "0"), 0, -60, 60) != 0) {
            return true;
        }
        if (group == null) {
            return false;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            String pin = flag("sb_pin_" + iconId(group.getChildAt(i)), "");
            if ("left".equals(pin) || "right".equals(pin) || "center".equals(pin)) {
                return true;
            }
        }
        return false;
    }

    /** Смена острова не ждёт паузу: свёрнутая капсула должна сразу вернуть значки на места. */
    private static void pokeNotes() {
        nextForce = android.os.SystemClock.uptimeMillis() + 280L;
        MAIN.removeCallbacks(RELAY);
        MAIN.post(RELAY);
        MAIN.postDelayed(RELAY, 70L);
        MAIN.postDelayed(RELAY, 180L);
        MAIN.postDelayed(RELAY, 420L);
        MAIN.postDelayed(RELAY, 900L);
    }

    /** Капсула и музыка меняют ширину полосы. Если пауза ещё не прошла, этот путь ждёт. Смена острова идёт через pokeNotes. */
    private static void scheduleNotes() {
        long now = android.os.SystemClock.uptimeMillis();
        if (now < nextForce) {
            return;
        }
        pokeNotes();
    }

    private static final Runnable RELAY = new Runnable() {
        @Override
        public void run() {
            forceNotes();
        }
    };

    private static void forceNotes() {
        ViewGroup group = lastNotes == null ? null : lastNotes.get();
        if (group == null || !group.isAttachedToWindow()) {
            return;
        }
        if (laying) {
            MAIN.postDelayed(RELAY, 70L);
            return;
        }
        if (stock() || !notesCustom(group)) {
            return;
        }
        laying = true;
        try {
            layoutNotes(group);
        } catch (Throwable ignored) {
        } finally {
            laying = false;
            try {
                islandLaid = islandOpen(group);
                widthLaid = group.getWidth() / 12;
            } catch (Throwable ignored) {
            }
        }
    }

    private static int notesSig(ViewGroup group) {
        int sig = group.getWidth() / 4 * 3 + group.getHeight() / 4 * 5 + group.getChildCount() * 17;
        boolean island = false;
        try {
            island = islandOpen(group);
        } catch (Throwable ignored) {
        }
        sig = sig * 2 + (island ? 1 : 0);
        int[] cap = capsuleBox(statusBarOf(group));
        if (cap == null) {
            sig += 5;
        } else {
            sig += 10007 + (cap[2] / 8) * 19 + (cap[0] / 16);
        }
        int shown = 0;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() == View.VISIBLE) {
                shown++;
            }
            sig += child.getWidth() + child.getLeft() / 8;
        }
        return sig + shown * 13;
    }

    /** Уведомления рисуются целиком. Точка остаётся только когда ряд уже некуда растить. */
    private static void layoutNotes(ViewGroup group) {
        if (stock()) {
            if (Boolean.TRUE.equals(group.getTag(0x51a71091))) {
                restore(group);
                shiftBar(group, 0);
                fitBar(group, 0);
                group.setTag(0x51a71091, Boolean.FALSE);
            }
            dropPins(statusBarOf(group));
            return;
        }
        try {
            pinPass(group);
        } catch (Throwable ignored) {
        }
        if (!notesCustom(group)) {
            // Сбрасываем сдвиг только если его ставили мы. Чужой translationX — это и есть ряд значков.
            if (Boolean.TRUE.equals(group.getTag(0x51a71091))) {
                restore(group);
                shiftBar(group, 0);
                fitBar(group, 0);
                group.setTag(0x51a71091, Boolean.FALSE);
            }
            return;
        }
        lastNotes = new java.lang.ref.WeakReference<ViewGroup>(group);
        group.setTag(0x51a71091, Boolean.TRUE);
        if (!"1".equals(flag("sb_notes_all", "1"))) {
            islandCapped = false;
            clearMarks(group);
            capLimit(group, 3);
            if (Boolean.TRUE.equals(group.getTag(0x51a71091))) {
                // Один раз вернуть масштаб. Translation не трогаем каждый кадр: иначе все значки
                // падают в одну точку поверх точки переполнения.
                for (int i = 0; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    child.setScaleX(1f);
                    child.setScaleY(1f);
                }
            }
            return;
        }
        openLimit(group);
        silence(group);
        unclip(group);
        boolean two = "1".equals(flag("sb_two", "0")) && !"icons".equals(flag("sb_two_what", "both"));
        float scale = pct(flag("sb_note_scale", "100"));
        int gap = gapOf("sb_note_gap");
        int extraX = num(flag("sb_note_dx", "0"), 0, -220, 160);
        int extraY = num(flag("sb_note_dy", "0"), 0, -80, 80);
        int vgap = num(flag("sb_note_vgap", "8"), 8, -150, 72);
        shiftBar(group, num(flag("sb_shift_y", "0"), 0, -60, 60));
        java.util.ArrayList<View> icons = new java.util.ArrayList<View>();
        View dot = null;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            String slot = slotOf(child);
            if (slot.contains("clock") || slot.contains("battery")) {
                continue;
            }
            if (isOverflow(slot)) {
                dot = child;
                continue;
            }
            if (!isIcon(child)) {
                continue;
            }
            icons.add(child);
        }
        java.util.ArrayList<View> aside = new java.util.ArrayList<View>();
        for (int i = icons.size() - 1; i >= 0; i--) {
            View child = icons.get(i);
            String pin = flag("sb_pin_" + iconId(child), "");
            if ("left".equals(pin) || "right".equals(pin) || "center".equals(pin)) {
                aside.add(child);
                icons.remove(i);
            }
        }
        int natural = 0;
        for (int i = 0; i < icons.size(); i++) {
            View child = icons.get(i);
            natural = Math.max(natural, Math.max(child.getWidth(), child.getHeight()));
        }
        if (natural < dp(group, 8)) {
            scheduleNotes();
            return;
        }
        int slot = natural;
        int want = num(flag("sb_note_slot", "0"), 0, 0, 40);
        if (want > 0) {
            slot = dp(group, want);
        } else if (slot > dp(group, 28)) {
            slot = dp(group, 28);
        }
        int icon = Math.max(dp(group, 10), Math.round(slot * scale));
        int step = Math.max(dp(group, 8), icon + dp(group, gap));
        int[] hole = holeOf(group);
        boolean cross = two || "1".equals(flag("sb_cross_hole", "0"));
        int room = roomWidth(group);
        if (!cross && hole != null) {
            room = Math.min(room, Math.max(step, hole[0] - dp(group, extraX)));
        }
        int[] cap = capsuleBox(statusBarOf(group));
        if (cap != null) {
            int[] groupAt = new int[2];
            group.getLocationOnScreen(groupAt);
            int capLeft = cap[0] - groupAt[0];
            if (capLeft > dp(group, 28)) {
                room = Math.min(room, Math.max(step, capLeft - dp(group, 6)));
            }
        }
        int fit = Math.max(1, room / Math.max(step, 1));
        int per = fit;
        int rows = two ? 2 : 1;
        if (two && icons.size() > 1) {
            int half = (icons.size() + 1) / 2;
            per = Math.min(half, fit);
        }
        int keep = num(flag("sb_island_keep", "3"), 3, 0, 8);
        boolean island = keep > 0 && cap != null && cap[2] >= dp(group, 64);
        islandCapped = island;
        if (island) {
            per = Math.min(per, keep);
        }
        int capacity = per * rows;
        int show = Math.min(icons.size(), capacity);
        boolean needDot = icons.size() > capacity;
        for (int i = 0; i < icons.size(); i++) {
            icons.get(i).setTag(0x51a71094, i < show ? "show" : "hide");
            if (i < show) {
                showState(icons.get(i), 0);
            } else if (needDot && dot == null && i == show) {
                showState(icons.get(i), 1);
            } else {
                showState(icons.get(i), 2);
            }
        }
        if (dot != null) {
            dot.setVisibility(needDot ? View.VISIBLE : View.GONE);
        }
        boolean odd = "odd".equals(flag("sb_note_order", "seq"));
        float rowH = Math.max(icon, dp(group, 12));
        float split = two ? dp(group, vgap) : 0f;
        if (two) {
            fitBar(group, Math.round(rowH * 2f + split + dp(group, 4)));
        }
        float start = dp(group, extraX);
        if ("left".equals(flag("sb_pin_note", ""))) {
            View bar = statusBarOf(group);
            int fix = num(flag("sb_fix_note_x", "0"), 0, -180, 220);
            if (bar != null) {
                int[] groupAt = new int[2];
                int[] barAt = new int[2];
                group.getLocationOnScreen(groupAt);
                bar.getLocationOnScreen(barAt);
                start = barAt[0] - groupAt[0] + dp(group, fix);
            }
        }
        int colCount = two && !odd ? Math.max(1, (show + 1) / 2) : per;
        for (int i = 0; i < show; i++) {
            int row;
            int col;
            if (!two) {
                row = 0;
                col = i;
            } else if (odd) {
                row = i % 2;
                col = i / 2;
            } else if ("2".equals(flag("sb_row_note", ""))) {
                row = 1;
                col = i;
            } else if ("1".equals(flag("sb_row_note", ""))) {
                row = 0;
                col = i;
            } else {
                row = i < colCount ? 0 : 1;
                col = row == 0 ? i : i - colCount;
            }
            float x = start + col * step;
            float y = dp(group, extraY) + (row == 0 ? 0f : rowH + split);
            if (!cross && hole != null && x + icon > hole[0]) {
                icons.get(i).setTag(0x51a71094, "hide");
                showState(icons.get(i), 2);
                continue;
            }
            lay(icons.get(i), scale, x - icons.get(i).getLeft(), y - icons.get(i).getTop());
        }
        if (needDot && dot != null) {
            int col = two ? Math.min(per - 1, show) : show;
            float x = start + col * step;
            float y = dp(group, extraY) + (two ? rowH + split : 0f);
            dot.setTranslationX(x - dot.getLeft());
            dot.setTranslationY(y - dot.getTop());
        }
        if (!aside.isEmpty()) {
            placeHeld(group, aside, scale);
        }
        try {
            laidSig = notesSig(group);
        } catch (Throwable ignored) {
        }
    }

    /** Индикаторы в две строки встают столбцами: нижний ровно под верхним, а не сбоку. */
    private static void layoutSys(ViewGroup group) {
        if (stock()) {
            restore(group);
            shiftBar(group, 0);
            fitBar(group, 0);
            return;
        }
        lastSys = new java.lang.ref.WeakReference<ViewGroup>(group);
        paintRinger(group);
        boolean two = "1".equals(flag("sb_two", "0")) && !"notes".equals(flag("sb_two_what", "both"));
        float scale = pct(flag("sb_sys_scale", "100"));
        int gap = gapOf("sb_sys_gap");
        int dx = num(flag("sb_sys_dx", "0"), 0, -160, 160);
        int dy = num(flag("sb_sys_dy", "0"), 0, -80, 80);
        int shift = num(flag("sb_shift_y", "0"), 0, -60, 60);
        trimSims(group);
        java.util.ArrayList<View> pinned = collectHeld(group);
        if (!two && Math.abs(scale - 1f) < 0.01f && gap == 0 && dx == 0 && dy == 0 && shift == 0) {
            placeHeld(group, pinned, 1f);
            parkRinger(group);
            keepOffHole(group);
            return;
        }
        silence(group);
        unclip(group);
        if (shift != 0 || two) {
            shiftBar(group, shift);
        }
        if (!two) {
            if (!(Math.abs(scale - 1f) < 0.01f && gap == 0 && dx == 0 && dy == 0)) {
                int seen = 0;
                for (int i = 0; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    if (child.getVisibility() != View.VISIBLE || held(child)) {
                        continue;
                    }
                    String slot = slotOf(child);
                    if (!"0".equals(flag("sb_keep_ends", "1")) && (slot.contains("clock") || slot.contains("battery"))) {
                        continue;
                    }
                    child.setScaleX(scale);
                    child.setScaleY(scale);
                    float tx = dp(group, dx) + seen * dp(group, gap);
                    int[] hole = holeOf(group);
                    if (!"1".equals(flag("sb_cross_hole", "0")) && hole != null) {
                        float left = child.getLeft() + tx;
                        if (left < hole[1]) {
                            tx += hole[1] - left;
                        }
                    }
                    child.setTranslationX(tx);
                    child.setTranslationY(dp(group, dy));
                    seen++;
                }
            }
            placeHeld(group, pinned, scale);
            parkRinger(group);
            return;
        }
        java.util.ArrayList<View> top = new java.util.ArrayList<View>();
        java.util.ArrayList<View> bottom = new java.util.ArrayList<View>();
        int natural = 0;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE || held(child)) {
                continue;
            }
            String slot = slotOf(child);
            if (!"0".equals(flag("sb_keep_ends", "1")) && (slot.contains("clock") || slot.contains("battery"))) {
                child.setScaleX(1f);
                child.setScaleY(1f);
                continue;
            }
            natural = Math.max(natural, Math.max(child.getWidth(), child.getHeight()));
            String raw = flag(rowKey(slot), "");
            if ("x".equals(raw)) {
                spanOne(child, group, rowKey(slot));
            } else if ("2".equals(raw)) {
                bottom.add(child);
            } else {
                top.add(child);
            }
        }
        sortIcons(top);
        sortIcons(bottom);
        if (natural < dp(group, 8)) {
            natural = dp(group, 16);
        }
        float icon = natural * scale;
        int vgap = num(flag("sb_sys_vgap", "8"), 8, -150, 72);
        float split = dp(group, vgap);
        float rowH = Math.max(icon, dp(group, 14));
        fitBar(group, Math.round(rowH * 2f + split + dp(group, 4)));
        float step = Math.max(dp(group, 8), icon + dp(group, gap));
        int cols = Math.max(top.size(), bottom.size());
        float right = group.getWidth() - dp(group, 1) + dp(group, dx);
        int rightPins = 0;
        for (int i = 0; i < pinned.size(); i++) {
            if ("right".equals(flag("sb_pin_" + iconId(pinned.get(i)), ""))) {
                rightPins++;
            }
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (slotOf(child).contains("battery")) {
                float edge = child.getLeft() + child.getTranslationX() - dp(group, 4);
                if (edge > dp(group, 20) && edge < right) {
                    right = edge;
                }
            }
        }
        right -= rightPins * step;
        float yTop = dp(group, dy);
        float yBot = rowH + split + dp(group, dy);
        for (int col = 0; col < cols; col++) {
            float x = right - (col + 1) * step;
            if (col < top.size()) {
                View child = top.get(col);
                lay(child, scale, x - child.getLeft(), yTop - child.getTop());
            }
            if (col < bottom.size()) {
                View child = bottom.get(col);
                lay(child, scale, x - child.getLeft(), yBot - child.getTop());
            }
        }
        nudgeRinger(group);
        placeHeld(group, pinned, scale);
    }

    private static void openLimit(ViewGroup group) {
        writeLimit(group, 24, true);
    }

    /** Выключено «все без точки»: вернуть обычные три значка и точку, а не ноль и не 24. */
    private static void capLimit(ViewGroup group) {
        writeLimit(group, 3, false);
    }

    private static void capLimit(ViewGroup group, int max) {
        writeLimit(group, max, false);
    }

    private static void clearMarks(ViewGroup group) {
        if (group == null) {
            return;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            group.getChildAt(i).setTag(0x51a71094, null);
        }
    }

    /**
     * raise — поднять потолок, если он меньше max.
     * Иначе опустить то, что модуль сам задрал (16 и выше), до обычных трёх.
     */
    private static void writeLimit(ViewGroup group, int max, boolean raise) {
        Class<?> type = group.getClass();
        while (type != null && type != Object.class) {
            java.lang.reflect.Field[] fields = type.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                String name = fields[i].getName();
                try {
                    fields[i].setAccessible(true);
                    if (fields[i].getType() == boolean.class
                            && (name.contains("ShowAll") || name.contains("showAll"))) {
                        fields[i].setBoolean(group, raise);
                    }
                    if (fields[i].getType() == int.class) {
                        String low = name.toLowerCase(java.util.Locale.ROOT);
                        boolean cap = low.contains("max") && (low.contains("icon") || low.contains("visible") || low.contains("static"));
                        if (!cap) {
                            continue;
                        }
                        int current = fields[i].getInt(group);
                        if (raise) {
                            if (current > 0 && current < max) {
                                fields[i].setInt(group, max);
                            }
                        } else if (current <= 0 || current >= 16) {
                            fields[i].setInt(group, max);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            type = type.getSuperclass();
        }
    }

    private static boolean isIcon(View child) {
        String name = child.getClass().getName();
        return name.contains("StatusBarIcon") || name.contains("NotificationIcon");
    }

    private static boolean isOverflow(String slot) {
        return slot.contains("overflow") || slot.contains("moreicon") || slot.contains("more_icon");
    }

    private static void showState(View child, int state) {
        try {
            try {
                XposedHelpers.callMethod(child, "setVisibleState", Integer.valueOf(state), Boolean.FALSE);
            } catch (Throwable second) {
                XposedHelpers.callMethod(child, "setVisibleState", Integer.valueOf(state));
            }
        } catch (Throwable ignored) {
        }
        if (state == 0) {
            child.setVisibility(View.VISIBLE);
            child.setAlpha(1f);
        } else if (state == 2) {
            child.setVisibility(View.INVISIBLE);
        }
    }

    /** Система каждый кадр снова ставит точку. В полосе уведомлений оставляем сам значок. */
    private static void hookIconState(ClassLoader loader, String name) {
        try {
            Class<?> clazz = Class.forName(name, false, loader);
            XposedBridge.hookAllMethods(clazz, "setVisibleState", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (stock()) {
                        return;
                    }
                    if (param.thisObject instanceof View
                            && "1".equals(String.valueOf(((View) param.thisObject).getTag(0x51a710a2)))) {
                        if (param.args != null && param.args.length > 0) {
                            param.args[0] = Integer.valueOf(2);
                        }
                        return;
                    }
                    if (param.args == null || param.args.length == 0 || !(param.args[0] instanceof Integer)) {
                        return;
                    }
                    if (((Integer) param.args[0]).intValue() == 0) {
                        if (param.thisObject instanceof View) {
                            View icon = (View) param.thisObject;
                            if (!"1".equals(flag("sb_notes_all", "1"))) {
                                icon.setTag(0x51a71094, null);
                                return;
                            }
                            if ("hide".equals(icon.getTag(0x51a71094))) {
                                param.args[0] = Integer.valueOf(2);
                            }
                        }
                        return;
                    }
                    if (!"1".equals(flag("sb_notes_all", "1")) || stock() || islandCapped) {
                        if (param.thisObject instanceof View) {
                            ((View) param.thisObject).setTag(0x51a71094, null);
                        }
                        return;
                    }
                    if (!(param.thisObject instanceof View)) {
                        return;
                    }
                    if (!inNoteBar((View) param.thisObject)) {
                        return;
                    }
                    param.args[0] = Integer.valueOf(0);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static boolean inNoteBar(View view) {
        View cur = view;
        for (int i = 0; i < 8 && cur != null; i++) {
            String name = cur.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("shade") || name.contains("stackscroll") || name.contains("aod")) {
                return false;
            }
            if (name.contains("notificationicon")) {
                return true;
            }
            Object parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
        return false;
    }

    private static int roomWidth(ViewGroup group) {
        View bar = statusBarOf(group);
        if (bar == null) {
            return Math.max(group.getWidth(), dp(group, 160));
        }
        int[] groupAt = new int[2];
        int[] barAt = new int[2];
        group.getLocationOnScreen(groupAt);
        bar.getLocationOnScreen(barAt);
        int limit = barAt[0] + bar.getWidth() - groupAt[0] - dp(group, 8);
        View sys = findSys(bar, 0);
        if (sys != null && sys != group) {
            int[] sysAt = new int[2];
            sys.getLocationOnScreen(sysAt);
            if (sysAt[0] > groupAt[0] + dp(group, 24)) {
                limit = sysAt[0] - groupAt[0] - dp(group, 6);
            }
        }
        return Math.max(group.getWidth(), limit);
    }

    /** Границы выреза в координатах группы: левый край и правый край вместе с зазором. */
    private static int[] holeOf(View group) {
        try {
            View bar = statusBarOf(group);
            if (bar == null) {
                return null;
            }
            android.view.WindowInsets insets = bar.getRootWindowInsets();
            if (insets == null) {
                return null;
            }
            android.view.DisplayCutout cut = insets.getDisplayCutout();
            if (cut == null) {
                return null;
            }
            java.util.List<android.graphics.Rect> rects = cut.getBoundingRects();
            if (rects == null || rects.isEmpty()) {
                return null;
            }
            int[] barAt = new int[2];
            int[] groupAt = new int[2];
            bar.getLocationOnScreen(barAt);
            group.getLocationOnScreen(groupAt);
            int center = barAt[0] + Math.max(bar.getWidth(), 1) / 2;
            android.graphics.Rect best = null;
            int bestDist = Integer.MAX_VALUE;
            for (int i = 0; i < rects.size(); i++) {
                android.graphics.Rect rect = rects.get(i);
                int dist = Math.abs(rect.centerX() - center);
                if (dist < bestDist) {
                    bestDist = dist;
                    best = rect;
                }
            }
            if (best == null || bestDist > dp(group, 120)) {
                return null;
            }
            int gap = dp(group, num(flag("sb_cut_gap", "16"), 16, 0, 64));
            return new int[]{best.left - groupAt[0] - gap, best.right - groupAt[0] + gap};
        } catch (Throwable t) {
            return null;
        }
    }

    /** Индикаторы одной строки не заходят левее выреза. Две строки этот зазор не держат. */
    private static void keepOffHole(ViewGroup group) {
        if ("1".equals(flag("sb_cross_hole", "0"))) {
            return;
        }
        if ("1".equals(flag("sb_two", "0")) && !"notes".equals(flag("sb_two_what", "both"))) {
            return;
        }
        int[] hole = holeOf(group);
        if (hole == null) {
            return;
        }
        int seen = 0;
        int step = dp(group, 18);
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) {
                continue;
            }
            String slot = slotOf(child);
            if (slot.contains("clock") || slot.contains("battery") || slot.contains("notif")) {
                continue;
            }
            float left = child.getLeft() + child.getTranslationX();
            if (left < hole[1]) {
                child.setTranslationX(hole[1] + seen * step - child.getLeft());
                seen++;
            }
        }
    }

    private static boolean islandOpen(View group) {
        View bar = statusBarOf(group);
        if (capsuleBox(bar) != null) {
            return true;
        }
        return android.os.SystemClock.uptimeMillis() < islandUntil;
    }

    /** Самая широкая плашка острова рядом с вырезом, включая развёрнутую запись. */
    private static int[] capsuleBox(View bar) {
        if (bar == null) {
            return null;
        }
        int[] at = new int[2];
        bar.getLocationOnScreen(at);
        int center = at[0] + Math.max(bar.getWidth(), 1) / 2;
        int bottom = at[1] + bar.getHeight() + dp(bar, 28);
        return widestCapsule(bar, center, bottom, 0);
    }

    private static int[] widestCapsule(View view, int center, int bottom, int depth) {
        if (view == null || depth > 8 || view.getVisibility() != View.VISIBLE) {
            return null;
        }
        int[] best = null;
        if (depth > 0) {
            int w = view.getWidth();
            int h = view.getHeight();
            if (w >= dp(view, 48) && w <= dp(view, 980) && h >= dp(view, 12) && h <= dp(view, 140)) {
                int[] at = new int[2];
                view.getLocationOnScreen(at);
                int mid = at[0] + w / 2;
                String low = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
                boolean skip = low.contains("clock") || low.contains("battery") || low.contains("notificationicon")
                        || low.contains("statusicon") || low.contains("iconcontainer") || low.contains("keyguard");
                boolean named = capsuleName(view);
                boolean band = !skip && Math.abs(mid - center) < dp(view, 110) && at[1] <= bottom;
                if ((named || band) && Math.abs(mid - center) < dp(view, 140)) {
                    best = new int[]{at[0], at[1], w, h};
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) view;
            for (int i = 0; i < parent.getChildCount(); i++) {
                int[] child = widestCapsule(parent.getChildAt(i), center, bottom, depth + 1);
                if (child != null && (best == null || child[2] > best[2])) {
                    best = child;
                }
            }
        }
        return best;
    }

    private static boolean findCapsule(View view, int center, int bottom, int depth) {
        if (view == null || depth > 8 || view.getVisibility() != View.VISIBLE) {
            return false;
        }
        if (depth > 0 && view.getWidth() >= dp(view, 48)) {
            int[] at = new int[2];
            view.getLocationOnScreen(at);
            int mid = at[0] + view.getWidth() / 2;
            boolean named = capsuleName(view);
            String low = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            boolean skip = low.contains("clock") || low.contains("battery") || low.contains("notif")
                    || low.contains("statusicon") || low.contains("iconcontainer") || low.contains("statusbar");
            boolean wide = !skip && view.getWidth() > dp(view, 72) && view.getWidth() < dp(view, 280)
                    && view.getHeight() < dp(view, 64);
            if ((named || wide) && Math.abs(mid - center) < dp(view, 48) && at[1] < bottom) {
                return true;
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) view;
            for (int i = 0; i < parent.getChildCount(); i++) {
                if (findCapsule(parent.getChildAt(i), center, bottom, depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean capsuleName(View view) {
        String low = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        String entry = "";
        try {
            if (view.getId() != View.NO_ID) {
                entry = view.getResources().getResourceEntryName(view.getId()).toLowerCase(java.util.Locale.ROOT);
            }
        } catch (Throwable ignored) {
        }
        String blob = low + " " + entry;
        return blob.contains("capsule") || blob.contains("seedling") || blob.contains("fluid")
                || blob.contains("island") || blob.contains("livealert")
                || blob.contains("seeding") || blob.contains("fluidcloud");
    }

    static void islandSeen() {
        islandUntil = android.os.SystemClock.uptimeMillis() + 320L;
        pokeNotes();
    }

    private static boolean islandHeard;

    private static void hearIsland(Context ctx) {
        if (islandHeard || ctx == null) {
            return;
        }
        islandHeard = true;
        try {
            android.content.IntentFilter filter = new android.content.IntentFilter("ru.nickstokes215.settings1plus.ISLAND");
            ctx.registerReceiver(new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(Context context, android.content.Intent intent) {
                    islandSeen();
                }
            }, filter, Context.RECEIVER_EXPORTED);
        } catch (Throwable t) {
            islandHeard = false;
        }
    }

    private static View findSys(View view, int depth) {
        if (view == null || depth > 8) {
            return null;
        }
        String name = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        if (name.contains("statusicon") && !name.contains("notif")) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) view;
            for (int i = 0; i < parent.getChildCount(); i++) {
                View found = findSys(parent.getChildAt(i), depth + 1);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void unclip(View from) {
        View cur = from;
        for (int i = 0; i < 6 && cur != null; i++) {
            if (cur instanceof ViewGroup) {
                ((ViewGroup) cur).setClipChildren(false);
                ((ViewGroup) cur).setClipToPadding(false);
            }
            Object parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
    }

    /** Исключение: знак на всю высоту полосы, со своими сдвигами и размером. */
    private static void spanOne(View child, ViewGroup group, String key) {
        String id = key.startsWith("sb_row_") ? key.substring(7) : "other";
        float fit = pct(flag("sb_ex_" + id + "_s", "100"));
        int dx = num(flag("sb_ex_" + id + "_x", "0"), 0, -120, 120);
        int dy = num(flag("sb_ex_" + id + "_y", "0"), 0, -60, 60);
        child.setPivotX(child.getWidth() / 2f);
        child.setPivotY(child.getHeight() / 2f);
        child.setScaleX(fit);
        child.setScaleY(fit);
        if (!(child.getTag(0x51a71073) instanceof Float)) {
            child.setTag(0x51a71073, Float.valueOf(child.getTranslationX()));
        }
        float baseX = ((Float) child.getTag(0x51a71073)).floatValue();
        float y = (group.getHeight() - child.getHeight()) / 2f - child.getTop();
        child.setTranslationX(baseX + dp(group, dx));
        child.setTranslationY(y + dp(group, dy));
        child.setTag(0x51a71071, "1");
        if (child instanceof ImageView) {
            gps((ImageView) child);
        }
    }

    private static void shiftBar(View from, int dyDp) {
        View cur = from;
        for (int i = 0; i < 6 && cur != null; i++) {
            String name = cur.getClass().getName();
            if (name.contains("StatusBarView") || name.contains("PhoneStatusBar")) {
                cur.setTranslationY(dp(cur, dyDp));
                return;
            }
            Object parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
    }

    /** Полоса вырастает на вторую строку. Ноль возвращает высоту, которая была до двух строк. */
    private static void fitBar(View from, int want) {
        View cur = from;
        for (int i = 0; i < 6 && cur != null; i++) {
            String name = cur.getClass().getName();
            if (name.contains("StatusBarView") || name.contains("PhoneStatusBar")) {
                ViewGroup.LayoutParams lp = cur.getLayoutParams();
                if (lp == null) {
                    return;
                }
                int live = cur.getHeight();
                if (!(cur.getTag(0x51a71072) instanceof Integer) && live > 8) {
                    cur.setTag(0x51a71072, Integer.valueOf(live));
                }
                int base = cur.getTag(0x51a71072) instanceof Integer
                        ? ((Integer) cur.getTag(0x51a71072)).intValue() : live;
                if (base < 8) {
                    return;
                }
                int next = want <= 0 ? base : Math.min(Math.max(base, want), base * 2 + dp(cur, 8));
                if (cur instanceof ViewGroup) {
                    ((ViewGroup) cur).setClipChildren(false);
                }
                if (lp.height != next) {
                    lp.height = next;
                    cur.setLayoutParams(lp);
                }
                return;
            }
            if (cur instanceof ViewGroup) {
                ((ViewGroup) cur).setClipChildren(false);
            }
            Object parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
    }

    /** Контейнер не доигрывает свою анимацию поверх нашей раскладки, иначе значки мигают. */
    private static void silence(ViewGroup group) {
        try {
            java.lang.reflect.Field field = group.getClass().getDeclaredField("mAnimationsEnabled");
            field.setAccessible(true);
            field.setBoolean(group, false);
        } catch (Throwable ignored) {
        }
    }

    private static void placeRow(java.util.ArrayList<View> row, ViewGroup group, float top, float rowH,
                                 float userScale, float icon, boolean fromLeft, int gapDp, int extraX, int extraY) {
        java.util.ArrayList<View> flow = new java.util.ArrayList<View>();
        java.util.ArrayList<View> pinned = new java.util.ArrayList<View>();
        String pinnedIds = ",";
        for (int i = 0; i < row.size(); i++) {
            View child = row.get(i);
            String id = iconId(child);
            String pin = flag("sb_pin_" + id, "");
            boolean hold = "left".equals(pin) || "right".equals(pin) || "center".equals(pin);
            if ("note".equals(id)) {
                flow.add(child);
            } else if (hold && pinnedIds.indexOf("," + id + ",") < 0) {
                pinned.add(child);
                pinnedIds = pinnedIds + id + ",";
            } else {
                flow.add(child);
            }
        }
        View bar = statusBarOf(group);
        int[] groupAt = new int[2];
        int[] barAt = new int[2];
        group.getLocationOnScreen(groupAt);
        float origin = 0f;
        float barW = group.getWidth();
        if (bar != null) {
            bar.getLocationOnScreen(barAt);
            origin = barAt[0] - groupAt[0];
            barW = bar.getWidth();
        }
        int n = flow.size();
        float gap = dp(group, gapDp);
        float pad = dp(group, 1);
        float x = fromLeft ? pad : group.getWidth() - pad - icon;
        if (fromLeft) {
            String pin = flag("sb_pin_note", "");
            if ("left".equals(pin)) {
                int fix = num(flag("sb_fix_note_x", "0"), 0, -180, 220);
                x = origin + dp(group, fix);
            } else if ("center".equals(pin)) {
                x = origin + (barW - icon) / 2f;
            } else if ("right".equals(pin)) {
                x = origin + barW - icon - pad;
            }
        }
        float step = fromLeft ? icon + gap : -(icon + gap);
        float y = top + Math.max(0f, (rowH - icon) / 2f);
        float ox = dp(group, extraX);
        float oy = dp(group, extraY);
        for (int i = 0; i < n; i++) {
            lay(flow.get(i), userScale, x - flow.get(i).getLeft() + ox, y - flow.get(i).getTop() + oy);
            x += step;
        }
        for (int i = 0; i < pinned.size(); i++) {
            View child = pinned.get(i);
            String id = iconId(child);
            String pin = flag("sb_pin_" + id, "");
            float px;
            if ("center".equals(pin)) {
                px = origin + (barW - icon) / 2f;
            } else if ("right".equals(pin)) {
                px = origin + barW - icon - dp(group, 2);
            } else {
                int fix = num(flag("sb_fix_" + id + "_x", "0"), 0, -180, 220);
                px = origin + dp(group, fix);
            }
            lay(child, userScale, px - child.getLeft(), y - child.getTop() + oy);
        }
    }

    private static void lay(View child, float scale, float tx, float ty) {
        child.setPivotX(0f);
        child.setPivotY(0f);
        child.setScaleX(scale);
        child.setScaleY(scale);
        child.setTranslationX(tx);
        child.setTranslationY(ty);
        child.setTag(0x51a71071, "1");
        if (child instanceof ImageView) {
            gps((ImageView) child);
        }
    }

    private static void sortIcons(java.util.ArrayList<View> row) {
        final String order = flag("sb_icon_order", "");
        java.util.Collections.sort(row, new java.util.Comparator<View>() {
            @Override
            public int compare(View a, View b) {
                return rank(iconId(a), order) - rank(iconId(b), order);
            }
        });
    }

    private static int rank(String id, String order) {
        if (order == null || order.length() == 0 || id == null) {
            return 1000;
        }
        String[] parts = order.split(",");
        for (int i = 0; i < parts.length; i++) {
            if (id.equals(parts[i].trim())) {
                return i;
            }
        }
        return 1000;
    }

    private static String iconId(View child) {
        String key = rowKey(slotOf(child));
        if (key.startsWith("sb_row_")) {
            return key.substring(7);
        }
        return "other";
    }

    private static View statusBarOf(View from) {
        View cur = from;
        for (int i = 0; i < 6 && cur != null; i++) {
            String name = cur.getClass().getName();
            if (name.contains("StatusBarView") || name.contains("PhoneStatusBar")) {
                return cur;
            }
            Object parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
        return null;
    }

    private static int gapOf(String key) {
        try {
            int raw = Integer.parseInt(flag(key, "0"));
            if (raw < -96) {
                return -96;
            }
            if (raw > 96) {
                return 96;
            }
            return raw;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static String rowOf(String slot, boolean firstHalf) {
        String key = rowKey(slot);
        String raw = flag(key, "");
        if ("1".equals(raw) || "2".equals(raw) || "x".equals(raw)) {
            return raw;
        }
        int mix = slot.hashCode();
        if (mix < 0) {
            mix = -mix;
        }
        return (mix & 1) == 0 ? "1" : "2";
    }

    private static String rowKey(String slot) {
        String extra = flag("sb_extra_pkgs", "");
        if (extra.length() > 0) {
            String[] parts = extra.split(",");
            for (int i = 0; i < parts.length; i++) {
                String pkg = parts[i].trim().toLowerCase(java.util.Locale.ROOT);
                if (pkg.length() > 2 && slot.contains(pkg)) {
                    return "sb_row_" + pkg.replace('.', '_');
                }
            }
        }
        if (slot.contains("s1p sound")) return "sb_row_mute";
        if (slot.contains("vowifi") || slot.contains("wfc")) return "sb_row_vowifi";
        if (slot.contains("volte") || slot.contains("hd")) return "sb_row_volte";
        if (slot.contains("wifi")) return "sb_row_wifi";
        if (slot.contains("mobile") || slot.contains("signal")) return "sb_row_mobile";
        if (slot.contains("location") || slot.contains("gps")) return "sb_row_gps";
        if (slot.contains("bluetooth") || slot.contains(" bt")) return "sb_row_bt";
        if (slot.contains("alarm")) return "sb_row_alarm";
        if (slot.contains("airplane") || slot.contains("flight")) return "sb_row_plane";
        if (slot.contains("nfc")) return "sb_row_nfc";
        if (slot.contains("headset") || slot.contains("headphone")) return "sb_row_headset";
        if (slot.contains("saver")) return "sb_row_saver";
        if (slot.contains("performance") || slot.contains("highperf")) return "sb_row_perf";
        if (slot.contains("zen") || slot.contains("dnd")) return "sb_row_dnd";
        if (slot.contains("vpn")) return "sb_row_vpn";
        if (slot.contains("mute") || slot.contains("silent") || slot.contains("ringer")) return "sb_row_mute";
        if (slot.contains("speed") || slot.contains("rate") || slot.contains("traffic")
                || slot.contains("netspeed") || slot.contains("realtime") || slot.contains("kb/s")
                || slot.contains("kbps")) {
            return "sb_row_speed";
        }
        if (slot.contains("notif")) return "sb_row_note";
        return "sb_row_other";
    }

    private static int num(String raw, int fallback, int min, int max) {
        try {
            int value = Integer.parseInt(raw);
            if (value < min) {
                return min;
            }
            if (value > max) {
                return max;
            }
            return value;
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static String slotOf(View child) {
        if (child != null && "s1p-ringer".equals(String.valueOf(child.getTag()))) {
            return "s1p sound";
        }
        String slot = "";
        try {
            Object value = XposedHelpers.callMethod(child, "getSlot");
            if (value != null) {
                slot = value.toString();
            }
        } catch (Throwable ignored) {
        }
        if (slot.length() == 0) {
            try {
                Object value = XposedHelpers.getObjectField(child, "mSlot");
                if (value != null) {
                    slot = value.toString();
                }
            } catch (Throwable ignored) {
            }
        }
        String name = child.getClass().getName();
        CharSequence described = child.getContentDescription();
        String desc = described == null ? "" : described.toString();
        return (slot + " " + name + " " + desc + " " + pkgOf(child)).toLowerCase(java.util.Locale.ROOT);
    }

    private static void labels(View bar) {
        lastBar = new java.lang.ref.WeakReference<View>(bar);
        if (bar instanceof ViewGroup) {
            shiftClock((ViewGroup) bar);
        }
        if (!(bar instanceof ViewGroup)) {
            return;
        }
        ViewGroup group = (ViewGroup) bar;
        if (stock()) {
            hideId(group, TAG);
            hideId(group, WEATHER);
            hideId(group, 0x51a71054);
            hideId(group, 0x51a71055);
            return;
        }
        if (quietScreen(bar) || dozing(bar)) {
            hideId(group, TAG);
            hideId(group, WEATHER);
            hideId(group, 0x51a71054);
            hideId(group, 0x51a71055);
            lockClock(group, "1".equals(flag("lock_hide_clock", "0")));
            return;
        }
        lockClock(group, false);
        String op = "";
        String wifi = "";
        String opSide = "left";
        String wifiSide = "left";
        String opRow = "1";
        String wifiRow = "1";
        boolean same = opSide.equals(wifiSide) && opRow.equals(wifiRow) && op.length() > 0 && wifi.length() > 0;
        String left = "";
        String right = "";
        String left2 = "";
        String right2 = "";
        if (same) {
            String joined = op + " | " + wifi;
            if ("right".equals(opSide)) {
                if ("2".equals(opRow)) {
                    right2 = joined;
                } else {
                    right = joined;
                }
            } else if ("2".equals(opRow)) {
                left2 = joined;
            } else {
                left = joined;
            }
        } else {
            left = pieceRow(op, opSide, "left", opRow, "1");
            right = pieceRow(op, opSide, "right", opRow, "1");
            left2 = pieceRow(op, opSide, "left", opRow, "2");
            right2 = pieceRow(op, opSide, "right", opRow, "2");
            left = join(left, pieceRow(wifi, wifiSide, "left", wifiRow, "1"));
            right = join(right, pieceRow(wifi, wifiSide, "right", wifiRow, "1"));
            left2 = join(left2, pieceRow(wifi, wifiSide, "left", wifiRow, "2"));
            right2 = join(right2, pieceRow(wifi, wifiSide, "right", wifiRow, "2"));
        }
        placeLine(group, TAG, left, "left", "1", "sb_op");
        placeLine(group, WEATHER, right, "right", "1", "sb_wifi");
        placeLine(group, 0x51a71054, left2, "left", "2", "sb_op");
        placeLine(group, 0x51a71055, right2, "right", "2", "sb_wifi");
    }

    private static String pieceRow(String text, String side, String wantSide, String row, String wantRow) {
        if (text == null || text.length() == 0) {
            return "";
        }
        if (!wantSide.equals(side) || !wantRow.equals(row)) {
            return "";
        }
        return text;
    }

    private static boolean dozing(View bar) {
        try {
            android.view.Display display = bar.getDisplay();
            if (display != null) {
                int state = display.getState();
                if (state == android.view.Display.STATE_DOZE
                        || state == android.view.Display.STATE_DOZE_SUSPEND
                        || state == android.view.Display.STATE_OFF) {
                    return true;
                }
            }
            android.os.PowerManager pm = (android.os.PowerManager) bar.getContext()
                    .getSystemService(Context.POWER_SERVICE);
            if (pm != null && !pm.isInteractive()) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** Часы в полосе на блокировке. На обычном экране вид возвращается. */
    private static void lockClock(View view, boolean hide) {
        walkClock(view, hide, 0);
    }

    private static void walkClock(View view, boolean hide, int depth) {
        if (view == null || depth > 7) {
            return;
        }
        String slot = slotOf(view);
        if (slot.contains("clock")) {
            if (hide) {
                if (view.getVisibility() != View.INVISIBLE) {
                    view.setTag(0x51a71060, Integer.valueOf(view.getVisibility()));
                    view.setVisibility(View.INVISIBLE);
                }
            } else if (view.getTag(0x51a71060) instanceof Integer) {
                view.setVisibility(((Integer) view.getTag(0x51a71060)).intValue());
                view.setTag(0x51a71060, null);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                walkClock(group.getChildAt(i), hide, depth + 1);
            }
        }
    }

    private static boolean quietScreen(View bar) {
        try {
            android.app.KeyguardManager km = (android.app.KeyguardManager) bar.getContext()
                    .getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null && km.isKeyguardLocked()) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        View root = bar.getRootView();
        return named(root, 0);
    }

    private static boolean named(View view, int depth) {
        if (view == null || depth > 5) {
            return false;
        }
        String name = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        if (name.contains("recents") || name.contains("overview")) {
            return view.isShown();
        }
        if (view instanceof ViewGroup && depth < 3) {
            ViewGroup group = (ViewGroup) view;
            int n = Math.min(group.getChildCount(), 8);
            for (int i = 0; i < n; i++) {
                if (named(group.getChildAt(i), depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void hideId(ViewGroup group, int id) {
        View line = group.findViewById(id);
        if (line != null) {
            line.setVisibility(View.GONE);
        }
    }

    private static String piece(String text, String mode, String want) {
        if (text == null || text.length() == 0 || "off".equals(mode)) {
            return "";
        }
        String side = "right".equals(mode) ? "right" : "left";
        return want.equals(side) ? text : "";
    }

    private static String join(String a, String b) {
        return join(a, b, "");
    }

    private static String join(String a, String b, String c) {
        StringBuilder sb = new StringBuilder();
        append(sb, a);
        append(sb, b);
        append(sb, c);
        return sb.toString();
    }

    private static void append(StringBuilder sb, String part) {
        if (part == null || part.length() == 0) {
            return;
        }
        if (sb.length() > 0) {
            sb.append(' ');
        }
        sb.append(part);
    }

    private static void placeLine(ViewGroup group, int id, String text, String side, String row, String style) {
        TextView line = group.findViewById(id);
        if (text.length() == 0) {
            if (line != null) {
                line.setVisibility(View.GONE);
            }
            return;
        }
        if (line == null) {
            line = new TextView(group.getContext());
            line.setId(id);
            line.setTextColor(Color.WHITE);
            line.setSingleLine(true);
            line.setClickable(false);
            group.addView(line, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        line.setVisibility(View.VISIBLE);
        line.setText(text);
        int sp = num(flag(style + "_sp", flag("sb_text_sp", "11")), 11, 6, 28);
        int weight = num(flag(style + "_w", "400"), 400, 100, 900);
        line.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        line.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, weight, false));
        line.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        boolean right = "right".equals(side);
        int dx = num(flag(style + "_dx", "0"), 0, -160, 160);
        int dy = num(flag(style + "_dy", "0"), 0, -80, 80);
        float x = right ? group.getWidth() - line.getMeasuredWidth() - dp(group, 6) : dp(group, 6);
        float y = (group.getHeight() - line.getMeasuredHeight()) / 2f;
        if ("2".equals(row) && "1".equals(flag("sb_two", "0"))) {
            y = group.getHeight() * 0.55f;
        }
        line.setX(x + dp(group, dx));
        line.setY(Math.max(0f, y + dp(group, dy)));
    }

    /** Имена активных операторов. Одна сим, вторая или обе через интерпункт. */
    static String operators(Context ctx, String mode) {
        try {
            SubscriptionManager sm = (SubscriptionManager) ctx.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            TelephonyManager tm = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE);
            if (sm == null || tm == null) {
                return "";
            }
            List<SubscriptionInfo> list = sm.getActiveSubscriptionInfoList();
            if (list == null || list.isEmpty()) {
                return "";
            }
            String first = nameOf(tm, list.get(0));
            String second = list.size() > 1 ? nameOf(tm, list.get(1)) : "";
            if ("sim1".equals(mode)) {
                return first;
            }
            if ("sim2".equals(mode)) {
                return second;
            }
            if (second.length() == 0) {
                return first;
            }
            if (first.length() == 0) {
                return second;
            }
            return first + " • " + second;
        } catch (Throwable t) {
            return "";
        }
    }

    private static String nameOf(TelephonyManager tm, SubscriptionInfo info) {
        try {
            String name = tm.createForSubscriptionId(info.getSubscriptionId()).getNetworkOperatorName();
            if (name == null) {
                return "";
            }
            return name.trim();
        } catch (Throwable t) {
            CharSequence carrier = info.getCarrierName();
            return carrier == null ? "" : carrier.toString().trim();
        }
    }

    private static void carrierLine(View host) {
        if (!(host instanceof ViewGroup)) {
            return;
        }
        View old = ((ViewGroup) host).findViewById(CARRIER);
        if (old != null) {
            ((ViewGroup) host).removeView(old);
        }
    }

    private static Context frontContext() {
        try {
            Class<?> thread = Class.forName("android.app.ActivityThread");
            Object app = thread.getMethod("currentApplication").invoke(null);
            if (app instanceof Context) {
                return (Context) app;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void gps(ImageView view) {
        if (stock() || !"1".equals(flag("sb_gps_old", "0"))) {
            return;
        }
        CharSequence desc = view.getContentDescription();
        String d = desc == null ? "" : desc.toString().toLowerCase(java.util.Locale.ROOT);
        boolean hinted = d.contains("location") || d.contains("gps") || d.contains("гео")
                || d.contains("местополож") || d.contains("поиск") || d.contains("search");
        if (!hinted) {
            String cls = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            Object parent = view.getParent();
            String pn = parent == null ? "" : parent.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (!cls.contains("location") && !cls.contains("gps") && !pn.contains("status")) {
                return;
            }
        }
        String slot = slotOf(view);
        String blob = slot + " " + d;
        if (!blob.contains("location") && !blob.contains("gps") && !blob.contains("гео") && !blob.contains("местополож")) {
            return;
        }
        boolean seek = d.contains("поиск") || d.contains("search") || d.contains("acquiring")
                || blob.contains("поиск") || blob.contains("search") || blob.contains("acquiring");
        remember(view);
        applyGps(view, seek);
    }

    private static void refreshGps() {
        for (int i = GPS_VIEWS.size() - 1; i >= 0; i--) {
            ImageView view = GPS_VIEWS.get(i).get();
            if (view == null) {
                GPS_VIEWS.remove(i);
                continue;
            }
            gps(view);
        }
    }

    private static void remember(ImageView view) {
        for (int i = GPS_VIEWS.size() - 1; i >= 0; i--) {
            ImageView old = GPS_VIEWS.get(i).get();
            if (old == null) {
                GPS_VIEWS.remove(i);
                continue;
            }
            if (old == view) {
                return;
            }
        }
        GPS_VIEWS.add(new java.lang.ref.WeakReference<ImageView>(view));
    }

    private static void applyGps(ImageView view, boolean seek) {
        Bitmap bitmap = seek ? seekIcon(view) : onIcon(view);
        int alpha = seek && !gpsBlink ? 70 : 255;
        if (view.getDrawable() instanceof BitmapDrawable) {
            Bitmap current = ((BitmapDrawable) view.getDrawable()).getBitmap();
            if (current == bitmap) {
                if (view.getImageAlpha() != alpha) {
                    view.setImageAlpha(alpha);
                }
                return;
            }
        }
        view.setImageDrawable(new BitmapDrawable(view.getResources(), bitmap));
        view.setImageAlpha(alpha);
    }

    private static Bitmap onIcon(View view) {
        if (gpsOn == null) {
            gpsOn = target(true);
        }
        return gpsOn;
    }

    private static Bitmap seekIcon(View view) {
        if (gpsSeek == null) {
            gpsSeek = target(false);
        }
        return gpsSeek;
    }

    /** Иконка GPS из Android 4: кольцо-мишень. Пустая середина — поиск, точка — сигнал есть. */
    private static Bitmap target(boolean fixed) {
        int s = 48;
        Bitmap bitmap = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(24, 24, 16, paint);
        canvas.drawCircle(24, 24, 8, paint);
        paint.setStrokeWidth(2f);
        canvas.drawLine(24, 2, 24, 8, paint);
        canvas.drawLine(24, 40, 24, 46, paint);
        canvas.drawLine(2, 24, 8, 24, paint);
        canvas.drawLine(40, 24, 46, 24, paint);
        if (fixed) {
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(24, 24, 3.5f, paint);
        }
        return bitmap;
    }

    private static String ssid(Context ctx) {
        String name = directSsid(ctx);
        if (name.length() > 0) {
            return name;
        }
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return "";
            }
            android.net.Network net = cm.getActiveNetwork();
            android.net.NetworkCapabilities caps = net == null ? null : cm.getNetworkCapabilities(net);
            if (caps != null && caps.getTransportInfo() instanceof WifiInfo) {
                name = clean(((WifiInfo) caps.getTransportInfo()).getSSID());
                if (name.length() > 0) {
                    return name;
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String directSsid(Context ctx) {
        try {
            WifiManager wifi = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) {
                return "";
            }
            WifiInfo info = wifi.getConnectionInfo();
            if (info == null) {
                return "";
            }
            String name = clean(info.getSSID());
            if (name.length() > 0) {
                return name;
            }
            int id = info.getNetworkId();
            java.util.List<android.net.wifi.WifiConfiguration> list = wifi.getConfiguredNetworks();
            if (list == null) {
                return "";
            }
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).networkId == id) {
                    return clean(list.get(i).SSID);
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String clean(String raw) {
        if (raw == null) {
            return "";
        }
        String name = raw.replace("\"", "").trim();
        if (name.length() == 0 || "<unknown ssid>".equals(name) || name.startsWith("0x")) {
            return "";
        }
        return name;
    }

    private static float pct(String raw) {
        try {
            int value = Integer.parseInt(raw);
            if (value < 40) {
                return 0.4f;
            }
            if (value > 220) {
                return 2.2f;
            }
            return value / 100f;
        } catch (Throwable t) {
            return 1f;
        }
    }

    private static int pctSp(String raw) {
        try {
            int value = Integer.parseInt(raw);
            if (value < 8) {
                return 8;
            }
            if (value > 16) {
                return 16;
            }
            return value;
        } catch (Throwable t) {
            return 11;
        }
    }

    private static int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }

    private static String flag(String key, String fallback) {
        return LiveFlag.get(key, fallback);
    }

    private static void hookMaxCount() {
        try {
            XposedBridge.hookAllMethods(android.content.res.Resources.class, "getInteger", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!"1".equals(flag("sb_notes_all", "1")) || stock()) {
                        return;
                    }
                    if (!(param.getResult() instanceof Integer) || param.args == null || param.args.length == 0) {
                        return;
                    }
                    int value = ((Integer) param.getResult()).intValue();
                    if (value <= 0 || value >= 12 || !(param.args[0] instanceof Integer)) {
                        return;
                    }
                    try {
                        String entry = ((android.content.res.Resources) param.thisObject)
                                .getResourceEntryName(((Integer) param.args[0]).intValue());
                        if (entry == null) {
                            return;
                        }
                        String low = entry.toLowerCase(java.util.Locale.ROOT);
                        if (low.contains("max") && (low.contains("icon") || low.contains("notif"))) {
                            param.setResult(Integer.valueOf(16));
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        try {
            XposedBridge.hookAllMethods(ClassLoader.class, "loadClass", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.getResult() instanceof Class)) {
                        return;
                    }
                    Class<?> clazz = (Class<?>) param.getResult();
                    String name = clazz.getName();
                    if (name == null) {
                        return;
                    }
                    String low = name.toLowerCase(java.util.Locale.ROOT);
                    if (low.contains("shade") || low.contains("aod")) {
                        return;
                    }
                    if (low.contains("iconmanager") || low.contains("notificationicon")) {
                        raiseMax(clazz);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static final java.util.Set<String> MAXED = java.util.Collections.synchronizedSet(
            new java.util.HashSet<String>());

    private static void raiseMax(Class<?> clazz) {
        if (clazz == null || !MAXED.add(clazz.getName())) {
            return;
        }
        java.lang.reflect.Method[] methods;
        try {
            methods = clazz.getDeclaredMethods();
        } catch (Throwable t) {
            return;
        }
        for (int i = 0; i < methods.length; i++) {
            java.lang.reflect.Method method = methods[i];
            if (method.getReturnType() != int.class || method.getParameterTypes().length > 1) {
                continue;
            }
            String low = method.getName().toLowerCase(java.util.Locale.ROOT);
            if (!(low.contains("max") && (low.contains("icon") || low.contains("static")))) {
                continue;
            }
            try {
                XposedBridge.hookMethod(method, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (stock() || !"1".equals(flag("sb_notes_all", "1"))) {
                            return;
                        }
                        if (param.getResult() instanceof Integer) {
                            int value = ((Integer) param.getResult()).intValue();
                            if (value > 0 && value < 16) {
                                param.setResult(Integer.valueOf(16));
                            }
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean held(View child) {
        String pin = flag("sb_pin_" + iconId(child), "");
        return "left".equals(pin) || "right".equals(pin) || "center".equals(pin);
    }

    private static java.util.ArrayList<View> collectHeld(ViewGroup group) {
        java.util.ArrayList<View> pinned = new java.util.ArrayList<View>();
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() == View.VISIBLE && held(child) && isIcon(child)) {
                pinned.add(child);
            }
        }
        return pinned;
    }

    private static void placeHeld(ViewGroup group, java.util.ArrayList<View> pinned, float scale) {
        if (pinned == null || pinned.isEmpty()) {
            return;
        }
        View bar = statusBarOf(group);
        int[] groupAt = new int[2];
        int[] barAt = new int[2];
        group.getLocationOnScreen(groupAt);
        float origin = 0f;
        float barW = group.getWidth();
        if (bar != null && bar.getWidth() > 0) {
            bar.getLocationOnScreen(barAt);
            origin = barAt[0] - groupAt[0];
            barW = bar.getWidth();
        }
        float rightEdge = origin + barW;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (slotOf(child).contains("battery") && child.getWidth() > 0) {
                float edge = child.getLeft() + child.getTranslationX();
                if (edge > origin + dp(group, 40)) {
                    rightEdge = Math.min(rightEdge, edge);
                }
            }
        }
        int rights = 0;
        int lefts = 0;
        for (int i = 0; i < pinned.size(); i++) {
            View child = pinned.get(i);
            String id = iconId(child);
            String pin = flag("sb_pin_" + id, "");
            float sc = scale;
            String custom = flag("sb_ex_" + id + "_s", "");
            if (custom.length() > 0) {
                sc = pct(custom);
            }
            int dx = num(flag("sb_ex_" + id + "_x", "0"), 0, -180, 180);
            int dy = num(flag("sb_ex_" + id + "_y", "0"), 0, -80, 80);
            float w = Math.max(dp(group, 12), Math.max(child.getWidth(), child.getHeight()) * sc);
            float x;
            if ("left".equals(pin)) {
                lefts++;
                x = origin + dp(group, dx) + (lefts - 1) * (w + dp(group, 2));
            } else if ("center".equals(pin)) {
                x = origin + (barW - w) / 2f + dp(group, dx);
            } else {
                rights++;
                x = rightEdge - rights * (w + dp(group, 2)) + dp(group, dx);
            }
            showState(child, 0);
            lay(child, sc, x - child.getLeft(), dp(group, dy) - child.getTop());
        }
    }

    private static void trimSims(ViewGroup group) {
        String mode = flag("sb_sim", "both");
        java.util.ArrayList<View> sims = new java.util.ArrayList<View>();
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            String slot = slotOf(child);
            boolean mobile = (slot.contains("mobile") || slot.contains("signal")) && !slot.contains("wifi");
            if (!mobile) {
                continue;
            }
            if ("1".equals(String.valueOf(child.getTag(0x51a71084))) && ("both".equals(mode) || mode.length() == 0)) {
                child.setVisibility(View.VISIBLE);
                child.setTag(0x51a71084, null);
            }
            if (child.getVisibility() == View.VISIBLE || "1".equals(String.valueOf(child.getTag(0x51a71084)))) {
                sims.add(child);
            }
        }
        if (sims.size() < 2 || "both".equals(mode) || mode.length() == 0) {
            return;
        }
        for (int i = 0; i < sims.size(); i++) {
            boolean hide = ("1".equals(mode) && i > 0) || ("2".equals(mode) && i == 0);
            View child = sims.get(i);
            if (hide) {
                child.setTag(0x51a71084, "1");
                child.setVisibility(View.INVISIBLE);
            } else if ("1".equals(String.valueOf(child.getTag(0x51a71084)))) {
                child.setVisibility(View.VISIBLE);
                child.setTag(0x51a71084, null);
            }
        }
    }

    private static String pkgOf(View child) {
        String direct = pkgField(child);
        if (direct.length() > 0) {
            return direct;
        }
        try {
            Object note = XposedHelpers.callMethod(child, "getNotification");
            String pkg = pkgFromNotif(note);
            if (pkg.length() > 0) {
                return pkg;
            }
        } catch (Throwable ignored) {
        }
        try {
            Object note = XposedHelpers.getObjectField(child, "mNotification");
            String pkg = pkgFromNotif(note);
            if (pkg.length() > 0) {
                return pkg;
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String pkgField(View child) {
        try {
            Object icon = XposedHelpers.callMethod(child, "getStatusBarIcon");
            if (icon != null) {
                Object pkg = XposedHelpers.getObjectField(icon, "pkg");
                if (pkg != null) {
                    return pkg.toString().toLowerCase(java.util.Locale.ROOT);
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String pkgFromNotif(Object note) {
        if (note == null) {
            return "";
        }
        try {
            if (note instanceof android.service.notification.StatusBarNotification) {
                String pkg = ((android.service.notification.StatusBarNotification) note).getPackageName();
                return pkg == null ? "" : pkg.toLowerCase(java.util.Locale.ROOT);
            }
        } catch (Throwable ignored) {
        }
        try {
            Object pkg = XposedHelpers.callMethod(note, "getPackageName");
            if (pkg != null) {
                return pkg.toString().toLowerCase(java.util.Locale.ROOT);
            }
        } catch (Throwable ignored) {
        }
        try {
            Object pkg = XposedHelpers.getObjectField(note, "pkg");
            if (pkg != null) {
                return pkg.toString().toLowerCase(java.util.Locale.ROOT);
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    /** Свои значки, которые пользователь увёл в ряд индикаторов, рисуются на полосе, не внутри обрезанного ряда уведомлений. */
    private static void pinPass(ViewGroup notes) {
        if (notes == null || stock()) {
            return;
        }
        View bar = statusBarOf(notes);
        if (!(bar instanceof ViewGroup)) {
            return;
        }
        ViewGroup host = (ViewGroup) bar;
        java.util.HashSet<String> live = new java.util.HashSet<String>();
        for (int i = 0; i < notes.getChildCount(); i++) {
            View child = notes.getChildAt(i);
            if (!isIcon(child)) {
                continue;
            }
            String id = pinId(child);
            String pin = flag("sb_pin_" + id, "");
            boolean heldPin = "left".equals(pin) || "right".equals(pin) || "center".equals(pin);
            if (!heldPin) {
                if ("1".equals(String.valueOf(child.getTag(0x51a710a2)))) {
                    child.setTag(0x51a710a2, null);
                    child.setAlpha(1f);
                    child.setTag(0x51a71094, null);
                    showState(child, 0);
                }
                continue;
            }
            live.add(id);
            child.setTag(0x51a710a2, "1");
            child.setTag(0x51a71094, "hide");
            showState(child, 2);
            child.setAlpha(0f);
            mirrorPin(host, child, id, pin);
        }
        for (int i = host.getChildCount() - 1; i >= 0; i--) {
            View child = host.getChildAt(i);
            Object tag = child.getTag();
            if (tag == null || !String.valueOf(tag).startsWith("s1p-pin")) {
                continue;
            }
            String id = String.valueOf(tag).substring(7);
            if (!live.contains(id)) {
                host.removeViewAt(i);
            }
        }
    }

    private static void dropPins(View bar) {
        if (!(bar instanceof ViewGroup)) {
            return;
        }
        ViewGroup host = (ViewGroup) bar;
        for (int i = host.getChildCount() - 1; i >= 0; i--) {
            Object tag = host.getChildAt(i).getTag();
            if (tag != null && String.valueOf(tag).startsWith("s1p-pin")) {
                host.removeViewAt(i);
            }
        }
    }

    private static String pinId(View child) {
        String id = iconId(child);
        if (id != null && id.length() > 0 && !"other".equals(id)) {
            return id;
        }
        String pkg = pkgOf(child);
        if (pkg.length() > 2) {
            return pkg.replace('.', '_');
        }
        return id == null ? "other" : id;
    }

    private static void mirrorPin(ViewGroup host, View src, String id, String pin) {
        String tag = "s1p-pin" + id;
        android.widget.ImageView mirror = null;
        for (int i = 0; i < host.getChildCount(); i++) {
            View child = host.getChildAt(i);
            if (tag.equals(String.valueOf(child.getTag())) && child instanceof android.widget.ImageView) {
                mirror = (android.widget.ImageView) child;
                break;
            }
        }
        if (mirror == null) {
            mirror = new android.widget.ImageView(host.getContext());
            mirror.setTag(tag);
            host.addView(mirror, new ViewGroup.LayoutParams(dp(host, 18), dp(host, 18)));
        }
        if (src instanceof android.widget.ImageView) {
            mirror.setImageDrawable(((android.widget.ImageView) src).getDrawable());
        }
        float sc = 1f;
        String custom = flag("sb_ex_" + id + "_s", "");
        if (custom.length() > 0) {
            sc = pct(custom);
        }
        int dx = num(flag("sb_ex_" + id + "_x", "0"), 0, -180, 180);
        int dy = num(flag("sb_ex_" + id + "_y", "0"), 0, -80, 80);
        int size = Math.max(dp(host, 12), Math.round(dp(host, 18) * sc));
        ViewGroup.LayoutParams lp = mirror.getLayoutParams();
        if (lp != null) {
            lp.width = size;
            lp.height = size;
            mirror.setLayoutParams(lp);
        }
        float y = (host.getHeight() - size) / 2f + dp(host, dy);
        float x;
        if ("left".equals(pin)) {
            x = dp(host, 56) + dp(host, dx);
        } else if ("center".equals(pin)) {
            x = (host.getWidth() - size) / 2f + dp(host, dx);
        } else {
            float right = host.getWidth() - size - dp(host, 6);
            for (int i = 0; i < host.getChildCount(); i++) {
                View child = host.getChildAt(i);
                if (child == mirror) {
                    continue;
                }
                if (slotOf(child).contains("battery") && child.getWidth() > 0) {
                    float edge = child.getLeft() + child.getTranslationX() - size - dp(host, 4);
                    if (edge > dp(host, 40)) {
                        right = Math.min(right, edge);
                    }
                }
            }
            int index = 0;
            for (int i = 0; i < host.getChildCount(); i++) {
                View child = host.getChildAt(i);
                String otherTag = String.valueOf(child.getTag());
                if (!otherTag.startsWith("s1p-pin") || otherTag.equals(tag)) {
                    continue;
                }
                if ("right".equals(flag("sb_pin_" + otherTag.substring(7), ""))) {
                    index++;
                }
            }
            x = right - index * (size + dp(host, 2)) + dp(host, dx);
        }
        mirror.setX(x);
        mirror.setY(Math.max(0f, y));
        mirror.setVisibility(View.VISIBLE);
    }

    /** Часы и дата в полосе. Календаря месяца тут нет: сдвиг только у этих видов. */
    private static void shiftClock(View view) {
        int dx = stock() ? 0 : num(flag("sb_clock_dx", "0"), 0, -180, 180);
        applyClock(view, dx, 0);
    }

    private static void applyClock(View view, int dxDp, int depth) {
        if (view == null || depth > 8) {
            return;
        }
        String low = view.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        String slot = "";
        try {
            slot = slotOf(view);
        } catch (Throwable ignored) {
        }
        boolean clock = slot.contains("clock") || low.contains("clock") || low.contains("headdate");
        if (clock) {
            view.setTranslationX(dp(view, dxDp));
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyClock(group.getChildAt(i), dxDp, depth + 1);
            }
        }
    }

    private static int ringerMode = Integer.MIN_VALUE;
    private static int ringerColor;
    private static boolean ringerWanted;

    /** Контейнер индикаторов приводит каждого ребёнка к StatusIconDisplayable. Обычная картинка его роняет. */
    private static void pullRinger(ViewGroup group) {
        String name = group.getClass().getName();
        if (!name.contains("StatusIcon")) {
            return;
        }
        for (int i = group.getChildCount() - 1; i >= 0; i--) {
            View child = group.getChildAt(i);
            if ("s1p-ringer".equals(String.valueOf(child.getTag()))) {
                group.removeViewAt(i);
            }
        }
    }

    private static ViewGroup ringerHost(ViewGroup group) {
        dropRinger(group);
        View bar = statusBarOf(group);
        if (bar instanceof ViewGroup) {
            dropRinger((ViewGroup) bar);
        }
        return null;
    }

    /** Свой значок звука снят: в ряду индикаторов он ронял Интерфейс. Остаётся штатный. */
    private static void dropRinger(ViewGroup group) {
        if (group == null) {
            return;
        }
        for (int i = group.getChildCount() - 1; i >= 0; i--) {
            View child = group.getChildAt(i);
            if ("s1p-ringer".equals(String.valueOf(child.getTag()))) {
                group.removeViewAt(i);
            }
        }
    }

    /** Значок звука рисуется на самой полосе, не внутри контейнера индикаторов. Иначе onMeasure роняет Интерфейс. */
    private static void paintRinger(ViewGroup group) {
        if (group == null) {
            return;
        }
        ViewGroup host = ringerHost(group);
        if (host == null) {
            return;
        }
        ImageView mark = null;
        for (int i = 0; i < host.getChildCount(); i++) {
            View child = host.getChildAt(i);
            if ("s1p-ringer".equals(String.valueOf(child.getTag())) && child instanceof ImageView) {
                mark = (ImageView) child;
                break;
            }
        }
        boolean on = "1".equals(flag("sb_ringer", "0"));
        if (!on) {
            if (mark != null && mark.getVisibility() != View.GONE) {
                mark.setVisibility(View.GONE);
            }
            if (ringerWanted) {
                ringerWanted = false;
                ringerMode = Integer.MIN_VALUE;
                muteSystem(host, false);
            }
            return;
        }
        if (!ringerWanted) {
            ringerWanted = true;
            muteSystem(host, true);
        }
        int mode = 2;
        try {
            android.media.AudioManager am = (android.media.AudioManager) host.getContext()
                    .getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                mode = am.getRingerMode();
            }
        } catch (Throwable ignored) {
        }
        if (mark == null) {
            if (host.isInLayout()) {
                host.post(new Runnable() {
                    @Override
                    public void run() {
                        paintRinger(group);
                    }
                });
                return;
            }
            mark = new ImageView(host.getContext());
            mark.setTag("s1p-ringer");
            mark.setId(0x51a71081);
            int size = dp(host, 18);
            host.addView(mark, new ViewGroup.LayoutParams(size, size));
        }
        int color = ringerColor != 0 ? ringerColor : clockColor(host);
        boolean same = mode == ringerMode && color == ringerColor && mark.getDrawable() != null;
        if (!same) {
            ringerMode = mode;
            ringerColor = color;
            mark.setImageDrawable(new BitmapDrawable(host.getResources(), ringerBitmap(dp(host, 18), mode, color)));
        }
        if (mark.getVisibility() != View.VISIBLE) {
            mark.setVisibility(View.VISIBLE);
        }
        seatRinger(group, host, mark);
    }

    private static void seatRinger(ViewGroup icons, ViewGroup host, View mark) {
        View battery = null;
        for (int i = 0; i < icons.getChildCount(); i++) {
            View child = icons.getChildAt(i);
            if (child != mark && slotOf(child).contains("battery") && child.getWidth() > 0) {
                battery = child;
                break;
            }
        }
        int dx = num(flag("sb_ringer_dx", "0"), 0, -160, 80);
        int dy = num(flag("sb_ringer_dy", "0"), 0, -40, 40);
        float x;
        float y;
        if (battery != null && battery.isShown()) {
            int[] at = new int[2];
            int[] bar = new int[2];
            battery.getLocationOnScreen(at);
            host.getLocationOnScreen(bar);
            x = at[0] - bar[0] - mark.getWidth() - dp(host, 2);
            y = at[1] - bar[1];
        } else {
            x = host.getWidth() - dp(host, 78);
            y = dp(host, 4);
        }
        mark.setX(x + dp(host, dx));
        mark.setY(y + dp(host, dy));
    }

    private static void nudgeRinger(ViewGroup group) {
        int dx = num(flag("sb_ringer_dx", "0"), 0, -160, 80);
        int dy = num(flag("sb_ringer_dy", "0"), 0, -40, 40);
        if (dx == 0 && dy == 0) {
            return;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (!"s1p-ringer".equals(String.valueOf(child.getTag())) || child.getVisibility() != View.VISIBLE) {
                continue;
            }
            child.setTranslationX(child.getTranslationX() + dp(group, dx));
            child.setTranslationY(child.getTranslationY() + dp(group, dy));
        }
    }

    private static void parkRinger(ViewGroup group) {
        View mark = null;
        View battery = null;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if ("s1p-ringer".equals(String.valueOf(child.getTag())) && child.getVisibility() == View.VISIBLE) {
                mark = child;
            } else if (slotOf(child).contains("battery") && child.getWidth() > 0) {
                battery = child;
            }
        }
        if (mark == null) {
            return;
        }
        int dx = num(flag("sb_ringer_dx", "0"), 0, -160, 80);
        int dy = num(flag("sb_ringer_dy", "0"), 0, -40, 40);
        float x = battery == null ? group.getWidth() - dp(group, 78) : battery.getX() - dp(group, 22);
        float y = battery == null ? 0f : battery.getY();
        mark.setTranslationX(x + dp(group, dx) - mark.getLeft());
        mark.setTranslationY(y + dp(group, dy) - mark.getTop());
    }

    private static int clockColor(View root) {
        int color = readClock(root, 0);
        if ((color >>> 24) < 40) {
            return 0xFFE6E6E6;
        }
        return color;
    }

    private static int readClock(View view, int depth) {
        if (view == null || depth > 6) {
            return 0;
        }
        if (view instanceof TextView) {
            String slot = slotOf(view);
            if (slot.contains("clock") || slot.contains("time")) {
                int color = ((TextView) view).getCurrentTextColor();
                if ((color >>> 24) > 40) {
                    return color;
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                int color = readClock(group.getChildAt(i), depth + 1);
                if (color != 0) {
                    return color;
                }
            }
        }
        return 0;
    }

    private static void muteSystem(View view, boolean hide, int depth) {
        if (view == null || depth > 8 || view.getId() == 0x51a71081) {
            return;
        }
        String slot = "";
        try {
            slot = slotOf(view);
        } catch (Throwable ignored) {
        }
        if (slot.contains("mute") || slot.contains("silent") || slot.contains("volume") || slot.contains("ringer")) {
            if (hide) {
                if (!"1".equals(String.valueOf(view.getTag(0x51a71085)))) {
                    view.setTag(0x51a71086, Float.valueOf(view.getAlpha()));
                    view.setTag(0x51a71085, "1");
                }
                view.setAlpha(0f);
            } else if ("1".equals(String.valueOf(view.getTag(0x51a71085)))) {
                float alpha = view.getTag(0x51a71086) instanceof Float
                        ? ((Float) view.getTag(0x51a71086)).floatValue() : 1f;
                view.setAlpha(alpha);
                view.setTag(0x51a71085, null);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                muteSystem(group.getChildAt(i), hide, depth + 1);
            }
        }
    }

    private static void muteSystem(View view, boolean hide) {
        muteSystem(view, hide, 0);
    }

    private static Bitmap ringerBitmap(int size, int mode, int color) {
        Bitmap bitmap = Bitmap.createBitmap(Math.max(8, size), Math.max(8, size), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.5f, size * 0.08f));
        paint.setStrokeCap(Paint.Cap.ROUND);
        float s = size;
        if (mode == 1) {
            canvas.drawLine(s * 0.28f, s * 0.35f, s * 0.28f, s * 0.65f, paint);
            canvas.drawLine(s * 0.48f, s * 0.22f, s * 0.48f, s * 0.78f, paint);
            canvas.drawLine(s * 0.68f, s * 0.12f, s * 0.68f, s * 0.88f, paint);
            return bitmap;
        }
        canvas.drawArc(s * 0.32f, s * 0.12f, s * 0.68f, s * 0.48f, 200f, 140f, false, paint);
        canvas.drawLine(s * 0.34f, s * 0.42f, s * 0.28f, s * 0.72f, paint);
        canvas.drawLine(s * 0.66f, s * 0.42f, s * 0.72f, s * 0.72f, paint);
        canvas.drawLine(s * 0.28f, s * 0.72f, s * 0.72f, s * 0.72f, paint);
        canvas.drawLine(s * 0.42f, s * 0.72f, s * 0.42f, s * 0.84f, paint);
        canvas.drawLine(s * 0.58f, s * 0.72f, s * 0.58f, s * 0.84f, paint);
        canvas.drawLine(s * 0.42f, s * 0.84f, s * 0.58f, s * 0.84f, paint);
        if (mode == 0) {
            canvas.drawLine(s * 0.18f, s * 0.18f, s * 0.82f, s * 0.82f, paint);
        }
        return bitmap;
    }
}
