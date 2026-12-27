package ru.nickstokes215.settings1plus;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Секунды у штатных часов экрана блокировки. Часы AOD не трогает.
 * Свой тикер, потому что прошивка обновляет эти часы раз в минуту.
 */
public final class LockSeconds {

    private static boolean hooked;
    private static final ThreadLocal<Boolean> BUSY = new ThreadLocal<Boolean>();
    private static WeakReference<TextView> clock;
    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static final Runnable TICK = new Runnable() {
        @Override
        public void run() {
            paint();
            if (clock != null && clock.get() != null) {
                HANDLER.postDelayed(this, 1000L);
            }
        }
    };

    private LockSeconds() {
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
                    if (Boolean.TRUE.equals(BUSY.get())) {
                        return;
                    }
                    if (!(param.thisObject instanceof TextView)) {
                        return;
                    }
                    TextView view = (TextView) param.thisObject;
                    if (!"1".equals(PrefsBus.peek("lock_seconds")) && !wanted(view.getContext())) {
                        return;
                    }
                    if (!looksLikeLockClock(view)) {
                        return;
                    }
                    clock = new WeakReference<TextView>(view);
                    HANDLER.removeCallbacks(TICK);
                    HANDLER.post(TICK);
                }
            });
            XposedBridge.log("SettingsPlus: секунды экрана блокировки слушаются");
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: секунды экрана блокировки " + t);
        }
    }

    private static boolean wanted(Context ctx) {
        String live = PrefsBus.peek("lock_seconds");
        if ("1".equals(live)) {
            return true;
        }
        if ("0".equals(live)) {
            return false;
        }
        try {
            Class<?> clazz = Class.forName("de.robv.android.xposed.XSharedPreferences");
            Object prefs = clazz.getConstructor(String.class, String.class)
                    .newInstance("ru.nickstokes215.settings1plus", "targets");
            clazz.getMethod("reload").invoke(prefs);
            Object value = clazz.getMethod("getString", String.class, String.class)
                    .invoke(prefs, "lock_seconds", "0");
            return "1".equals(value);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean looksLikeLockClock(TextView view) {
        CharSequence text = view.getText();
        if (text == null || !text.toString().matches("\\d{1,2}:\\d{2}(:\\d{2})?")) {
            return false;
        }
        String entry = "";
        try {
            if (view.getId() != android.view.View.NO_ID) {
                entry = view.getResources().getResourceEntryName(view.getId()).toLowerCase(Locale.ROOT);
            }
        } catch (Throwable ignored) {
        }
        String blob = view.getClass().getName().toLowerCase(Locale.ROOT) + " " + entry;
        if (blob.contains("status") || blob.contains("carrier") || blob.contains("aod")) {
            return false;
        }
        boolean clock = blob.contains("clock");
        boolean keyguard = false;
        android.view.ViewParent parent = view.getParent();
        int depth = 0;
        while (parent instanceof android.view.View && depth < 12) {
            String name = parent.getClass().getName().toLowerCase(Locale.ROOT);
            if (name.contains("keyguard") || name.contains("lockscreen") || name.contains("lock_screen")) {
                keyguard = true;
            }
            if (name.contains("statusbar") || name.contains("status_bar") || name.contains("aod")) {
                return false;
            }
            parent = parent.getParent();
            depth++;
        }
        return clock && keyguard;
    }

    private static void paint() {
        TextView view = clock == null ? null : clock.get();
        if (view == null || !wanted(view.getContext())) {
            return;
        }
        try {
            KeyguardManager km = (KeyguardManager) view.getContext().getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null && !km.isKeyguardLocked()) {
                return;
            }
        } catch (Throwable ignored) {
        }
        String next = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        CharSequence now = view.getText();
        if (now != null && next.contentEquals(now)) {
            return;
        }
        try {
            BUSY.set(Boolean.TRUE);
            view.setText(next);
        } catch (Throwable ignored) {
        } finally {
            BUSY.remove();
        }
    }
}
