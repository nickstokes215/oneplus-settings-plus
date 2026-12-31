package ru.nickstokes215.settings1plus;

import android.content.Context;
import android.media.AudioManager;
import android.view.Display;
import android.view.KeyEvent;
import android.view.Surface;
import android.view.WindowManager;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Клавиши громкости меняются местами по ориентации.
 * «Громкость +» на физической клавише вверх ничего не перехватывает.
 * «Громкость −» на клавише вверх съедает нажатие и крутит тише, и наоборот.
 * Внешний и внутренний экран OnePlus Open — разные карты: кнопки при раскрытии стоят иначе.
 * Пока тумблер выключен, клавиши штатные. Хук только в system_server.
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
        boolean inner = inner(ctx);
        int rot = rotation(ctx);
        String natural = up ? "plus" : "minus";
        String pose = "port_";
        String legacy = "port_";
        if (rot == Surface.ROTATION_90) {
            pose = "land90_";
            legacy = "land_";
        } else if (rot == Surface.ROTATION_270) {
            pose = "land270_";
            legacy = "land_";
        }
        String prefix = (inner ? "vol_in_" : "vol_") ;
        String act = LiveFlag.get(prefix + pose + (up ? "up" : "down"), "");
        if (act.length() == 0) {
            act = LiveFlag.get(prefix + legacy + (up ? "up" : "down"), natural);
        }
        // Старые значения 5.57 (медиа, яркость, глотать) больше не действия. Клавиша остаётся штатной.
        if (!"plus".equals(act) && !"minus".equals(act)) {
            return;
        }
        if (natural.equals(act)) {
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (event.getRepeatCount() == 0 && now - lastAt < 40L) {
            return;
        }
        lastAt = now;
        if (nudge(ctx, "plus".equals(act))) {
            param.setResult(Integer.valueOf(0));
        }
    }

    /** true — нажатие съедено. raise крутит тот поток, который система считает текущим. */
    private static boolean nudge(Context ctx, boolean raise) {
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) {
                return false;
            }
            am.adjustVolume(raise ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
            return true;
        } catch (Throwable t) {
            XposedBridge.log("SettingsPlus: хук упал VolumeOrient.nudge " + t.getClass().getSimpleName());
            return false;
        }
    }

    /** Внутренний экран раскладушки шире ~600 dp. Крышка OnePlus Open около 400 dp. */
    private static boolean inner(Context ctx) {
        try {
            return ctx.getResources().getConfiguration().smallestScreenWidthDp >= 600;
        } catch (Throwable t) {
            return false;
        }
    }

    private static int rotation(Context ctx) {
        try {
            WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
            if (wm == null || wm.getDefaultDisplay() == null) {
                return Surface.ROTATION_0;
            }
            return wm.getDefaultDisplay().getRotation();
        } catch (Throwable t) {
            return Surface.ROTATION_0;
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
