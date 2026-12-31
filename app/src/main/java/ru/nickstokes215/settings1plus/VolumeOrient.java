package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.media.AudioManager;
import android.provider.Settings;
import android.view.Display;
import android.view.KeyEvent;
import android.view.Surface;
import android.view.WindowManager;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Кнопки громкости по ориентации. Пока тумблер выключен или действие «как в системе», клавиша идёт штатно.
 * Хук только в system_server. Чужой процесс его не ставит.
 */
public final class VolumeOrient {

    private static boolean hooked;
    private static long lastAt;

    private VolumeOrient() {
    }

    public static void install(ClassLoader loader) {
        if (hooked) {
            return;
        }
        hooked = true;
        try {
            Class<?> pwm = Class.forName("com.android.server.policy.PhoneWindowManager", false, loader);
            XposedBridge.hookAllMethods(pwm, "interceptKeyBeforeQueueing", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        take(param);
                    } catch (Throwable t) {
                        XposedBridge.log("SettingsPlus: хук упал VolumeOrient " + t);
                    }
                }
            });
            XposedBridge.log("SettingsPlus: громкость по ориентации в android");
        } catch (Throwable t) {
            hooked = false;
            XposedBridge.log("SettingsPlus: хук упал VolumeOrient " + t.getClass().getSimpleName());
        }
    }

    private static void take(XC_MethodHook.MethodHookParam param) {
        if (!"1".equals(LiveFlag.get("vol_on", "0")) || param.args == null) {
            return;
        }
        KeyEvent event = null;
        for (int i = 0; i < param.args.length; i++) {
            if (param.args[i] instanceof KeyEvent) {
                event = (KeyEvent) param.args[i];
                break;
            }
        }
        if (event == null || event.getAction() != KeyEvent.ACTION_DOWN) {
            return;
        }
        int code = event.getKeyCode();
        boolean up = code == KeyEvent.KEYCODE_VOLUME_UP;
        boolean down = code == KeyEvent.KEYCODE_VOLUME_DOWN;
        if (!up && !down) {
            return;
        }
        Context ctx = contextOf(param.thisObject);
        if (ctx == null) {
            return;
        }
        boolean land = landscape(ctx);
        String key = (land ? "vol_land_" : "vol_port_") + (up ? "up" : "down");
        String act = LiveFlag.get(key, "stock");
        if (act == null || act.length() == 0 || "stock".equals(act)) {
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (event.getRepeatCount() == 0 && now - lastAt < 40L) {
            return;
        }
        lastAt = now;
        if (apply(ctx, act, up)) {
            param.setResult(Integer.valueOf(0));
        }
    }

    private static boolean apply(Context ctx, String act, boolean up) {
        try {
            if ("none".equals(act)) {
                return true;
            }
            if ("bright".equals(act)) {
                int cur = Settings.System.getInt(ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
                int next = up ? Math.min(255, cur + 18) : Math.max(1, cur - 18);
                Settings.System.putInt(ctx.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, next);
                return true;
            }
            int stream = AudioManager.STREAM_MUSIC;
            if ("ring".equals(act)) {
                stream = AudioManager.STREAM_RING;
            } else if ("alarm".equals(act)) {
                stream = AudioManager.STREAM_ALARM;
            }
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) {
                return false;
            }
            am.adjustStreamVolume(stream, up ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
            return true;
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: хук упал VolumeOrient.apply " + t.getClass().getSimpleName());
            return false;
        }
    }

    private static boolean landscape(Context ctx) {
        try {
            WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
            if (wm == null) {
                return false;
            }
            Display display = wm.getDefaultDisplay();
            if (display == null) {
                return false;
            }
            int rot = display.getRotation();
            return rot == Surface.ROTATION_90 || rot == Surface.ROTATION_270;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Context contextOf(Object host) {
        try {
            Object value = XposedHelpers.getObjectField(host, "mContext");
            if (value instanceof Context) {
                return (Context) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
